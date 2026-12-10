package com.focusly.app.feature.finance

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun FinanceScreen(onBack: () -> Unit, vm: FinanceViewModel = hiltViewModel(), quickExpense: Boolean = false, onQuickConsumed: () -> Unit = {}) {
  val filter by vm.filter.collectAsStateWithLifecycle()
  val categories by vm.categories.collectAsStateWithLifecycle()
  val balance by vm.balance.collectAsStateWithLifecycle()
  val totals by vm.totals.collectAsStateWithLifecycle()
  val categoryTotals by vm.categoryTotals.collectAsStateWithLifecycle()
  val daily by vm.dailyTotals.collectAsStateWithLifecycle()
  val budgets by vm.budgets.collectAsStateWithLifecycle()
  val budgetTotals by vm.budgetTotals.collectAsStateWithLifecycle()
  val budgetCategories by vm.budgetCategoryTotals.collectAsStateWithLifecycle()
  val transactions by vm.transactions.collectAsStateWithLifecycle()
  val transactionLimit by vm.transactionLimit.collectAsStateWithLifecycle()
  val savings by vm.savingsGoals.collectAsStateWithLifecycle()
  val recurring by vm.recurring.collectAsStateWithLifecycle()
  val selectedId by vm.selectedSavingsId.collectAsStateWithLifecycle()
  val selectedSavings by vm.savingsGoal.collectAsStateWithLifecycle()
  val contributions by vm.contributions.collectAsStateWithLifecycle()
  val contributionLimit by vm.loadedContributionLimit.collectAsStateWithLifecycle()
  val trend by vm.savingsTrend.collectAsStateWithLifecycle()
  val busy by vm.busy.collectAsStateWithLifecycle()
  val error by vm.error.collectAsStateWithLifecycle()
  val exported by vm.exportResult.collectAsStateWithLifecycle()
  var transactionEditor by remember { mutableStateOf<FinanceTransactionEntity?>(null) }
  var savingsEditor by remember { mutableStateOf<SavingsGoalEntity?>(null) }
  var contributionEditor by remember { mutableStateOf<SavingsContributionEntity?>(null) }
  var deleteContribution by remember { mutableStateOf<Long?>(null) }
  var deleteSavings by remember { mutableStateOf(false) }
  var manager by remember { mutableStateOf<String?>(null) }
  var menu by remember { mutableStateOf(false) }
  var pendingFilter by remember { mutableStateOf(filter) }
  val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let { vm.exportCsv(it, pendingFilter) } }
  val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let { vm.exportPdf(it, pendingFilter) } }
  fun newTransaction(type: String) {
    val time = LocalTime.now()
    transactionEditor = FinanceTransactionEntity(type = type, amountMinor = 0, categoryId = categories.firstOrNull { it.type == type }?.id ?: 0, date = LocalDate.now().toString(), timeMinutes = time.hour * 60 + time.minute)
  }
  LaunchedEffect(quickExpense, categories) {
    if (quickExpense && categories.any { it.type == "EXPENSE" }) {
      vm.openSavings(null)
      newTransaction("EXPENSE")
      onQuickConsumed()
    }
  }
  BackHandler(selectedId != null) { vm.openSavings(null) }

  Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton({ if (selectedId != null) vm.openSavings(null) else onBack() }) { Icon(Icons.Outlined.ArrowBack, "Back") }
      Column(Modifier.weight(1f)) {
        Text(if (selectedId == null) "Finance & Savings" else "Savings Goal Detail", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(if (selectedId == null) "Your local money tracker" else "Recorded savings · On this device", color = TextMuted, fontSize = 11.sp)
      }
      Box {
        IconButton({ menu = true }) { Icon(Icons.Outlined.MoreVert, "Finance actions") }
        DropdownMenu(menu, { menu = false }) {
          DropdownMenuItem(text = { Text("Manage categories") }, onClick = { manager = "categories"; menu = false })
          DropdownMenuItem(text = { Text("Recurring records") }, onClick = { manager = "recurring"; menu = false })
          DropdownMenuItem(text = { Text("Export selected CSV") }, onClick = { menu = false; pendingFilter = filter; csv.launch("Focusly-finance-${filter.start}-${filter.end}.csv") })
          DropdownMenuItem(text = { Text("Export PDF report") }, onClick = { menu = false; pendingFilter = filter; pdf.launch("Focusly-finance-${filter.start}-${filter.end}.pdf") })
        }
      }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = FinanceGreen)
    if (error != null) Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(error ?: "", Modifier.weight(1f), color = Rose, fontSize = 12.sp)
      IconButton({ vm.error.value = null }) { Icon(Icons.Outlined.Close, "Dismiss error", modifier = Modifier.size(16.dp)) }
    }

    if (selectedId != null) {
      val record = selectedSavings?.takeIf { it.goal.id == selectedId }
      if (record == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = FinanceGreen) }
      else SavingsDetail(record, contributions, trend, contributionLimit,
        onEdit = { savingsEditor = record.goal }, onDelete = { deleteSavings = true },
        onAdd = { contributionEditor = SavingsContributionEntity(goalId = record.goal.id, amountMinor = 0, date = LocalDate.now().toString()) },
        onEditContribution = { contributionEditor = it }, onDeleteContribution = { deleteContribution = it }, onMore = vm::loadMoreContributions)
    } else {
      LazyColumn(Modifier.fillMaxSize().testTag("finance-list"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(filter.start.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            IconButton({ vm.changeMonth(-1) }) { Icon(Icons.Outlined.ChevronLeft, "Previous month") }
            IconButton({ vm.changeMonth(1) }) { Icon(Icons.Outlined.ChevronRight, "Next month") }
          }
        }
        item {
          Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(FinanceGreen.copy(alpha = .23f), Card))).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("TOTAL RECORDED BALANCE", color = TextMuted, fontSize = 10.sp, letterSpacing = .7.sp)
            Text(FinanceMath.formatMoney(balance), fontSize = 33.sp, fontWeight = FontWeight.SemiBold, color = if (balance < 0) Peach else TextPrimary)
            Text("Lifetime income less expenses · All entries stay local", color = TextMuted, fontSize = 10.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              FinanceMetric("Period income", FinanceMath.formatMoney(totals.incomeMinor), FinanceGreen, Modifier.weight(1f))
              FinanceMetric("Period spend", FinanceMath.formatMoney(totals.expenseMinor), Peach, Modifier.weight(1f))
            }
          }
        }
        item {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FinanceAction("Expense", Icons.Outlined.NorthEast, FinanceGreen, Modifier.weight(1f)) { newTransaction("EXPENSE") }
            FinanceAction("Income", Icons.Outlined.SouthWest, FinanceTeal, Modifier.weight(1f)) { newTransaction("INCOME") }
            FinanceAction("Budget", Icons.Outlined.AccountBalanceWallet, Purple, Modifier.weight(1f)) { manager = "budgets" }
            FinanceAction("Target", Icons.Outlined.Savings, Peach, Modifier.weight(1f)) { savingsEditor = SavingsGoalEntity(name = "", targetAmountMinor = 0) }
          }
        }
        item {
          AppCard(Modifier.fillMaxWidth()) {
            SectionLabel("Monthly budgets", "Manage") { manager = "budgets" }
            Text("Calendar month ${YearMonth.from(filter.start)}", color = TextMuted, fontSize = 10.sp)
            if (budgets.isEmpty()) Text("Set an overall or category limit to see your pacing.", color = TextMuted, fontSize = 12.sp)
            budgets.forEach { budget ->
              val spent = if (budget.categoryKey == 0L) budgetTotals.expenseMinor else budgetCategories.find { it.categoryId == budget.categoryKey }?.totalMinor ?: 0
              val status = FinanceMath.budget(budget.limitMinor, spent)
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (budget.categoryKey == 0L) "Overall" else categories.find { it.id == budget.categoryKey }?.name ?: "Category", fontSize = 12.sp)
                Text("${status.usagePercent}% used", color = if (status.remainingMinor < 0) Rose else TextMuted, fontSize = 11.sp)
              }
              Text("${FinanceMath.formatMoney(spent)} / ${FinanceMath.formatMoney(budget.limitMinor)}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
              FinanceProgress(status.fraction, if (status.remainingMinor < 0) Rose else FinanceGreen)
              Text("${FinanceMath.formatMoney(status.remainingMinor)} remaining", color = if (status.remainingMinor < 0) Rose else FinanceGreen, fontSize = 11.sp)
            }
          }
        }
        item {
          AppCard(Modifier.fillMaxWidth()) {
            SectionLabel("Spending by Category")
            if (categoryTotals.isEmpty()) Text("Log your first expense to build this chart.", color = TextMuted, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              FinanceDonut(categoryTotals.map { Color(it.color) to it.totalMinor }, totals.expenseMinor)
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                categoryTotals.take(5).forEach { category ->
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Color(category.color)))
                    Text(category.name, Modifier.weight(1f).padding(start = 5.dp), fontSize = 10.sp, maxLines = 1)
                    Text("${(FinanceMath.ratio(category.totalMinor, totals.expenseMinor) * 100).toInt()}%", fontSize = 10.sp, color = TextMuted)
                  }
                }
              }
            }
            categoryTotals.forEach { category ->
              Row(Modifier.fillMaxWidth().clickable { vm.setFilter(filter.copy(type = "EXPENSE", categoryId = category.categoryId)) }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(31.dp).clip(RoundedCornerShape(9.dp)).background(Color(category.color).copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                  Icon(financeIcon(category.icon), null, tint = Color(category.color), modifier = Modifier.size(18.dp))
                }
                Column(Modifier.weight(1f).padding(start = 9.dp)) { Text(category.name, fontSize = 12.sp); Text("${category.transactionCount} transactions", color = TextMuted, fontSize = 10.sp) }
                Text(FinanceMath.formatMoney(category.totalMinor), fontSize = 13.sp, fontWeight = FontWeight.Medium)
              }
            }
          }
        }
        if (daily.isNotEmpty()) item {
          AppCard(Modifier.fillMaxWidth()) {
            SectionLabel("Daily income trend")
            FinanceBarChart(daily.takeLast(14).map { it.date.takeLast(2) to it.incomeMinor }, FinanceGreen)
            SectionLabel("Daily expense trend")
            FinanceBarChart(daily.takeLast(14).map { it.date.takeLast(2) to it.expenseMinor }, Peach)
            Text("Recorded days · Latest ${daily.size.coerceAtMost(14)} days in period", fontSize = 10.sp, color = TextMuted)
          }
        }
        item { SectionLabel("Savings Goals", "New vault") { savingsEditor = SavingsGoalEntity(name = "", targetAmountMinor = 0) } }
        if (savings.isEmpty()) item { EmptyState("Start a savings vault", "Give a personal target a deadline and record your contributions.", "Create vault") { savingsEditor = SavingsGoalEntity(name = "", targetAmountMinor = 0) } }
        items(savings, key = { "savings-${it.goal.id}" }) { record ->
          AppCard(Modifier.fillMaxWidth().clickable { vm.openSavings(record.goal.id) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(financeIcon(record.goal.icon), null, tint = Color(record.goal.color), modifier = Modifier.size(27.dp))
              Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(record.goal.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                categories.find { it.id == record.goal.categoryId }?.let { category ->
                  Text(category.name, color = TextMuted, fontSize = 11.sp)
                }
                Text(record.goal.deadline?.let { "Target: $it" } ?: "No deadline", color = TextMuted, fontSize = 10.sp)
              }
              Icon(Icons.Outlined.ChevronRight, "Open savings goal", tint = Color(record.goal.color))
            }
            FinanceProgress(FinanceMath.ratio(record.currentAmountMinor, record.goal.targetAmountMinor), Color(record.goal.color))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(FinanceMath.formatMoney(record.currentAmountMinor), fontSize = 12.sp)
              Text("${FinanceMath.formatMoney(record.goal.targetAmountMinor)} target", fontSize = 11.sp, color = TextMuted)
            }
          }
        }
        item {
          SectionLabel("Transaction History", "Filters") { manager = "filters" }
          OutlinedTextField(filter.query, { vm.filter.value = filter.copy(query = it) }, Modifier.fillMaxWidth(), placeholder = { Text("Search notes or categories", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Outlined.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp))
          Spacer(Modifier.height(9.dp))
          FinanceChoices(listOf("all" to "All", "EXPENSE" to "Expenses", "INCOME" to "Income"), filter.type ?: "all", { vm.setFilter(filter.copy(type = it.takeUnless { value -> value == "all" }, categoryId = null)) }, FinanceGreen)
          Text("${filter.start} → ${filter.end}${filter.categoryId?.let { " · ${categories.find { category -> category.id == it }?.name ?: "Category"}" } ?: ""}", Modifier.padding(top = 8.dp), fontSize = 10.sp, color = TextMuted)
        }
        if (transactions.isEmpty()) item { EmptyState("No transactions here", "Your selected filters have no records. Add an entry or choose another period.", "Log expense") { newTransaction("EXPENSE") } }
        items(transactions, key = { "transaction-${it.transaction.id}" }) { record -> TransactionRow(record) { transactionEditor = record.transaction } }
        if (transactions.size >= transactionLimit) item { TextButton(vm::loadMoreTransactions, Modifier.fillMaxWidth()) { Text("Load more transactions", color = FinanceGreen) } }
        item { PrimaryButton("＋ Log Quick Expense", { newTransaction("EXPENSE") }, color = FinanceGreen) }
      }
    }
  }
  transactionEditor?.let { TransactionEditor(it, categories, vm) { transactionEditor = null } }
  savingsEditor?.let { SavingsEditor(it, categories, vm) { savingsEditor = null } }
  contributionEditor?.let { ContributionEditor(it, vm) { contributionEditor = null } }
  when (manager) {
    "categories" -> CategoryManager(categories, vm) { manager = null }
    "budgets" -> BudgetManager(YearMonth.from(filter.start), categories, budgets, vm) { manager = null }
    "recurring" -> RecurringManager(categories, recurring, vm) { manager = null }
    "filters" -> FinanceFilterEditor(filter, categories, { manager = null }) { vm.setFilter(it); manager = null }
  }
  deleteContribution?.let { id -> FinanceDeleteDialog("Delete contribution?", "This removes the recorded contribution and updates your vault balance.", { deleteContribution = null }, { vm.deleteContribution(id); deleteContribution = null }) }
  if (deleteSavings && selectedId != null) FinanceDeleteDialog("Delete savings vault?", "This removes the vault and its contribution history.", { deleteSavings = false }, { vm.deleteSavings(selectedId!!) { deleteSavings = false } })
  exported?.let { FinanceExportDialog(it, { vm.exportResult.value = null }, { vm.error.value = it }) }
}

@Composable
private fun FinanceMetric(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
  Column(modifier.clip(RoundedCornerShape(11.dp)).background(Bg.copy(alpha = .55f)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
    Text(label, color = TextMuted, fontSize = 10.sp)
    Text(value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
private fun FinanceAction(label: String, icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
  Column(modifier.clip(RoundedCornerShape(16.dp)).background(Card).clickable(onClick = onClick).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(color.copy(alpha = .14f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = color, modifier = Modifier.size(23.dp)) }
    Text(label, fontSize = 10.sp)
  }
}

@Composable
private fun TransactionRow(record: FinanceTransactionRecord, onClick: () -> Unit) {
  val tx = record.transaction
  Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(37.dp).clip(CircleShape).background(Color(record.categoryColor).copy(alpha = .15f)), contentAlignment = Alignment.Center) { Icon(financeIcon(record.categoryIcon), null, tint = Color(record.categoryColor), modifier = Modifier.size(21.dp)) }
    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
      Text(tx.note.ifBlank { record.categoryName }, maxLines = 2, fontSize = 13.sp, fontWeight = FontWeight.Medium)
      Text("${record.categoryName} · ${tx.date}${tx.timeMinutes?.let { " · ${LocalTime.of(it / 60, it % 60)}" } ?: ""}", fontSize = 10.sp, color = TextMuted)
      if (tx.isRecurringGenerated) Text("Scheduled record", fontSize = 9.sp, color = Purple)
    }
    Text("${if (tx.type == "INCOME") "+" else "−"}${FinanceMath.formatMoney(tx.amountMinor)}", color = if (tx.type == "INCOME") FinanceGreen else TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
  }
}

@Composable
private fun SavingsDetail(record: SavingsGoalRecord, contributions: List<SavingsContributionEntity>, trend: List<SavingsMonthTotal>, contributionLimit: Int, onEdit: () -> Unit, onDelete: () -> Unit, onAdd: () -> Unit, onEditContribution: (SavingsContributionEntity) -> Unit, onDeleteContribution: (Long) -> Unit, onMore: () -> Unit) {
  val goal = record.goal
  val accent = Color(goal.color)
  val remaining = (goal.targetAmountMinor - record.currentAmountMinor).coerceAtLeast(0)
  val deadline = goal.deadline?.let(LocalDate::parse)
  val days = deadline?.let { ChronoUnit.DAYS.between(LocalDate.now(), it) }
  val bars = remember(trend) {
    (5L downTo 0L).map { offset ->
      val month = YearMonth.now().minusMonths(offset)
      month.atDay(1).format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault())) to (trend.find { it.monthKey == month.toString() }?.totalMinor ?: 0L)
    }
  }
  LazyColumn(Modifier.fillMaxSize().testTag("finance-savings-detail"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    item {
      AppCard(Modifier.fillMaxWidth(), color = accent.copy(alpha = .12f)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Icon(financeIcon(goal.icon), null, tint = accent)
          Text("PERSONAL SAVINGS", Modifier.weight(1f).padding(start = 7.dp), color = TextMuted, fontSize = 10.sp)
          IconButton(onEdit) { Icon(Icons.Outlined.Edit, "Edit savings vault", tint = TextMuted) }
        }
        Text(goal.name, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
        Text(goal.deadline?.let { "Target: $it${days?.let { count -> " · ${if (count < 0) "Overdue" else "$count days remaining"}" } ?: ""}" } ?: "No deadline", color = TextMuted, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
          Column { Text("CURRENT RECORDED SAVINGS", color = TextMuted, fontSize = 9.sp); Text(FinanceMath.formatMoney(record.currentAmountMinor), fontSize = 32.sp, color = accent, fontWeight = FontWeight.SemiBold) }
          Column(horizontalAlignment = Alignment.End) { Text("TARGET", color = TextMuted, fontSize = 9.sp); Text(FinanceMath.formatMoney(goal.targetAmountMinor), fontSize = 17.sp) }
        }
        FinanceProgress(FinanceMath.ratio(record.currentAmountMinor, goal.targetAmountMinor), accent)
        Text("${(FinanceMath.ratio(record.currentAmountMinor, goal.targetAmountMinor) * 100).toInt()}% achieved · ${FinanceMath.formatMoney(remaining)} remaining", fontSize = 11.sp, color = accent)
        if (days != null && days > 0 && remaining > 0) Text("${FinanceMath.formatMoney((remaining + days - 1) / days)} / day to reach the deadline", fontSize = 12.sp)
        if (goal.note.isNotBlank()) Text(goal.note, color = TextMuted, fontSize = 12.sp)
      }
    }
    item { SectionLabel("Milestone Roadmap") }
    items(listOf(25, 50, 75, 100), key = { "milestone-$it" }) { percent ->
      val amount = (goal.targetAmountMinor * percent + 99) / 100
      val complete = record.currentAmountMinor >= amount
      Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Card).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (complete) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (complete) accent else TextMuted)
        Column(Modifier.weight(1f).padding(start = 10.dp)) { Text("${if (percent == 100) "Final goal" else "Milestone"} · $percent%", fontSize = 13.sp); Text(FinanceMath.formatMoney(amount), color = TextMuted, fontSize = 11.sp) }
        Text(if (complete) "Completed" else "Pending", color = if (complete) accent else TextMuted, fontSize = 10.sp)
      }
    }
    item {
      AppCard(Modifier.fillMaxWidth()) {
        SectionLabel("Contribution Cadence")
        FinanceBarChart(bars, accent)
        Text("Last six calendar months · Recorded deposits", color = TextMuted, fontSize = 10.sp)
      }
    }
    item { PrimaryButton("＋ Record Contribution", onAdd, color = accent) }
    item { SectionLabel("Contribution History") }
    if (contributions.isEmpty()) item { EmptyState("No contributions yet", "Record the amount you have saved toward this target.", "Record first contribution", onAdd) }
    items(contributions, key = { it.id }) { contribution ->
      Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Card).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Savings, null, tint = accent)
        Column(Modifier.weight(1f).padding(start = 9.dp).clickable { onEditContribution(contribution) }) { Text(contribution.note.ifBlank { "Savings contribution" }, fontSize = 13.sp); Text(contribution.date, color = TextMuted, fontSize = 10.sp) }
        Text("+${FinanceMath.formatMoney(contribution.amountMinor)}", color = accent, fontSize = 12.sp)
        IconButton({ onDeleteContribution(contribution.id) }, Modifier.size(35.dp)) { Icon(Icons.Outlined.DeleteOutline, "Delete contribution", tint = TextMuted, modifier = Modifier.size(18.dp)) }
      }
    }
    if (contributions.size >= contributionLimit) item { TextButton(onMore, Modifier.fillMaxWidth()) { Text("Load older contributions") } }
    item { Text("Your vault is a local savings record. Deposits and withdrawals at a bank remain under your control.", color = TextMuted, fontSize = 11.sp) }
    item { TextButton(onDelete, Modifier.fillMaxWidth()) { Text("Delete savings vault", color = Rose) } }
  }
}
