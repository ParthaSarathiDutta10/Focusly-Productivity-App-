package com.focusly.app.feature.insights

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import com.focusly.app.core.export.*
import com.focusly.app.core.usage.*
import com.focusly.app.feature.finance.*
import com.focusly.app.feature.habits.HabitCalculations
import com.focusly.app.feature.life.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.*
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private fun decimal(value: Double) = String.format(Locale.US, "%.1f", value)
data class ReviewRange(val from: LocalDate = LocalDate.now().minusDays(6), val through: LocalDate = LocalDate.now())
data class ReviewHabitStreak(val id: Long, val name: String, val current: Int, val start: Int, val longest: Int)
data class ReviewCore(val tasks: ReviewTaskCounts = ReviewTaskCounts(), val focus: FocusSummary = FocusSummary(),
  val days: List<FocusDay> = emptyList(), val habitRate: Double = 0.0, val successes: Int = 0,
  val missed: Double = 0.0, val streak: Int = 0, val habitStreak: Int = 0, val bestDay: String = "No activity",
  val streakStart: Int = 0, val streakLongest: Int = 0, val habitStreaks: List<ReviewHabitStreak> = emptyList())
data class ReviewMonthBudget(val month: String, val limit: Long, val spent: Long) {
  val remaining get() = limit - spent
}
data class ReviewMoney(val totals: FinancePeriodTotals = FinancePeriodTotals(), val top: String = "No expenses",
  val budget: Long = 0, val contributions: Long = 0, val budgets: List<ReviewMonthBudget> = emptyList())
data class ReviewExtra(val goalUpdates: Int = 0, val usage: UsageReport = UsageReport(false, false),
  val goals: List<GoalPeriodProgress> = emptyList())
data class ReviewMetric(val label: String, val value: String, val number: Double? = null, val unit: String = "", val rate: Boolean = false, val minor: Long? = null) {
  fun comparison(old: ReviewMetric?): String {
    val before = old?.number ?: return ""
    val now = number ?: return ""
    val absolute = if (minor != null && old.minor != null) {
      val delta = minor - old.minor
      "${if (delta > 0) "+" else ""}${FinanceMath.formatMoney(delta)}"
    } else String.format(Locale.US, if (rate) "%+.1f pp" else "%+.1f%s", now - before, unit)
    return "Change: $absolute · ${InsightMath.change(now, before)}"
  }
}
data class ReviewData(val range: ReviewRange = ReviewRange(), val core: ReviewCore = ReviewCore(),
  val money: ReviewMoney = ReviewMoney(), val extra: ReviewExtra = ReviewExtra()) {
  fun metrics(): List<ReviewMetric> = listOf(
    ReviewMetric("Most productive day", core.bestDay),
    ReviewMetric("Tasks completed", "${core.tasks.completed}", core.tasks.completed.toDouble()),
    ReviewMetric("Tasks created", "${core.tasks.created}", core.tasks.created.toDouble()),
    ReviewMetric("Habit success", "${decimal(core.habitRate * 100)}%", core.habitRate * 100, rate = true),
    ReviewMetric("Successful habit logs", "${core.successes}", core.successes.toDouble()),
    ReviewMetric("Missed habit opportunities", decimal(core.missed), core.missed),
    ReviewMetric("Focus minutes", "${core.focus.millis / 60000}", core.focus.millis / 60000.0, " min"),
    ReviewMetric("Completed Pomodoros", "${core.focus.completed}", core.focus.completed.toDouble()),
    ReviewMetric("Focus streak at period end", "${core.streak} days", core.streak.toDouble(), " days"),
    ReviewMetric("Longest focus streak by period end", "${core.streakLongest} days", core.streakLongest.toDouble(), " days"),
    ReviewMetric("Best current habit streak", "${core.habitStreak}", core.habitStreak.toDouble()),
    ReviewMetric("Income", FinanceMath.formatMoney(money.totals.incomeMinor), money.totals.incomeMinor.toDouble(), minor = money.totals.incomeMinor),
    ReviewMetric("Expenses", FinanceMath.formatMoney(money.totals.expenseMinor), money.totals.expenseMinor.toDouble(), minor = money.totals.expenseMinor),
    ReviewMetric("Top expense category", money.top),
    ReviewMetric("Savings contributions", FinanceMath.formatMoney(money.contributions), money.contributions.toDouble(), minor = money.contributions),
    ReviewMetric("Goals advanced", "${extra.goals.count { it.delta.signum() > 0 }}", extra.goals.count { it.delta.signum() > 0 }.toDouble()),
    ReviewMetric("Goal progress records", "${extra.goalUpdates}", extra.goalUpdates.toDouble()),
    ReviewMetric("Screen time", if (extra.usage.available) "${extra.usage.totalMillis / 60000} min" else "Usage Access required or unavailable",
      if (extra.usage.available) extra.usage.totalMillis / 60000.0 else null, " min"),
    ReviewMetric("Most-used apps", if (extra.usage.available) extra.usage.topApps.take(3).joinToString("; ") { "${it.name} ${it.foregroundMillis / 60000}m" }.ifBlank { "No data" } else "Unavailable"),
  ) + listOf(ReviewMetric("Monthly budget status", money.budgets.joinToString("; ") { budget ->
    if (budget.limit <= 0) "${budget.month}: not set" else "${budget.month}: ${FinanceMath.formatMoney(budget.spent)} spent / ${FinanceMath.formatMoney(budget.limit)}; ${FinanceMath.formatMoney(budget.remaining)} remaining"
  })) + extra.goals.map { goal -> ReviewMetric("Goal #${goal.id}: ${goal.name}",
    "${goal.end.toPlainString()} / ${goal.target.toPlainString()} (${decimal(goal.fraction * 100)}%); period change ${goal.delta.toPlainString()}", goal.fraction * 100, rate = true) }
  fun rows() = metrics().map { it.label to it.value }
}
data class ReviewComparison(val current: ReviewData = ReviewData(), val previous: ReviewData = ReviewData(), val loaded: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReviewsViewModel @Inject constructor(private val db: FocuslyDatabase, private val usage: AndroidUsageProvider) : ViewModel() {
  val range = MutableStateFlow(ReviewRange()); val monthly = MutableStateFlow(false)
  private val refresh = MutableStateFlow(0)
  fun refresh() { refresh.update { it + 1 } }
  private fun review(r: ReviewRange, today: LocalDate): Flow<ReviewData> {
    val cutoff = minOf(r.through, today); val start = localStamp(r.from); val end = localStamp(cutoff.plusDays(1))
    val base = combine(db.dao().reviewTaskCounts(start, end), db.dao().focusSummary(start, end), db.dao().focusDays(0, end)) { tasks, focus, days -> Triple(tasks, focus, days) }
    val core = combine(base, db.dao().habits(), db.dao().entriesThrough(cutoff.toString()), db.dao().completedTaskDays(start, end)) { base, habits, entries, taskDays ->
      val active = habits.filterNot { it.archived }; val grouped = entries.groupBy { it.habitId }
      val result = ReviewMath.habits(active, entries, r.from, cutoff)
      val days = base.third.filter { it.date in r.from.toString()..cutoff.toString() }
      val streaks = InsightMath.streaks(base.third, cutoff)
      val before = InsightMath.streaks(base.third, r.from.minusDays(1)).current
      val habitStreaks = active.map { habit ->
        val history = grouped[habit.id].orEmpty()
        ReviewHabitStreak(habit.id, habit.name, HabitCalculations.currentStreak(habit, history, cutoff),
          HabitCalculations.currentStreak(habit, history, r.from.minusDays(1)), HabitCalculations.streaks(habit, history, cutoff).maxOfOrNull { it.length } ?: 0)
      }.sortedWith(compareByDescending<ReviewHabitStreak> { it.current }.thenBy { it.name })
      val best = ReviewMath.mostProductive(r.from, cutoff, taskDays, days, active, entries)
      ReviewCore(base.first, base.second, days, result.rate, result.successes, result.missed, streaks.current,
        habitStreaks.maxOfOrNull { it.current } ?: 0, best?.let { "${it.date} · ${it.score}/100" } ?: "No activity", before, streaks.longest, habitStreaks)
    }
    val months = generateSequence(YearMonth.from(r.from)) { it.plusMonths(1) }.takeWhile { it <= YearMonth.from(r.through) }.toList()
    val budgetFlows = months.map { month -> combine(db.financeDao().budgets(month.toString()),
      db.financeDao().totals(month.atDay(1).toString(), month.atEndOfMonth().toString())) { budgets, totals ->
      ReviewMonthBudget(month.toString(), budgets.firstOrNull { it.categoryKey == 0L }?.limitMinor ?: 0, totals.expenseMinor)
    } }
    val budgets = combine(budgetFlows) { it.toList() }
    val money = combine(db.financeDao().totals(r.from.toString(), cutoff.toString()), db.financeDao().categoryTotals(r.from.toString(), cutoff.toString()),
      budgets, db.lifeDao().savingsInRange(r.from.toString(), cutoff.toString())) { totals, categories, budgets, savings ->
      ReviewMoney(totals, categories.firstOrNull()?.name ?: "No expenses", budgets.firstOrNull()?.limit ?: 0, savings, budgets)
    }
    val usageFlow = flow {
      emit(if (cutoff < r.from) UsageReport(usage.hasAccess(), false, message = "Future periods have no usage data") else usage.usage(r.from, cutoff))
    }.catch { emit(UsageReport(usage.hasAccess(), false, message = it.message)) }
    val extra = combine(db.lifeDao().goalProgressCount(r.from.toString(), cutoff.toString()),
      usageFlow, db.goalsDao().reviewGoalSnapshots(start, end)) { goals, screen, snapshots ->
      ReviewExtra(goals, screen, snapshots.map(ReviewMath::goal))
    }
    return combine(core, money, extra) { a, b, c -> ReviewData(r, a, b, c) }.flowOn(Dispatchers.Default)
  }
  val comparison = combine(range, monthly, refresh, localDayClock()) { range, monthly, _, today -> Triple(range, monthly, today) }
    .flatMapLatest { (range, monthly, today) -> flow {
      emit(ReviewComparison())
      emitAll(combine(review(range, today), review(ReviewMath.previousRange(range, monthly), today)) { current, previous -> ReviewComparison(current, previous, true) })
    } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReviewComparison())
}

@Composable
fun ReviewsScreen(onBack: () -> Unit, vm: ReviewsViewModel = hiltViewModel()) {
  var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }; val date = LocalDate.parse(dateText)
  var period by rememberSaveable { mutableStateOf("Week") }
  val from = if (period == "Month") date.withDayOfMonth(1) else date.minusDays((date.dayOfWeek.value - 1).toLong())
  val through = if (period == "Month") YearMonth.from(from).atEndOfMonth() else from.plusDays(6)
  LaunchedEffect(from, through, period) { vm.monthly.value = period == "Month"; vm.range.value = ReviewRange(from, through) }
  val comparison by vm.comparison.collectAsStateWithLifecycle()
  val current = comparison.current; val previous = comparison.previous
  val metrics = remember(current) { current.metrics() }; val old = remember(previous) { previous.metrics().associateBy { it.label } }
  val context = LocalContext.current; val scope = rememberCoroutineScope()
  var busy by remember { mutableStateOf(false) }; var result by remember { mutableStateOf<Pair<Uri, String>?>(null) }
  var error by remember { mutableStateOf<String?>(null) }; var pending by remember { mutableStateOf<ReviewComparison?>(null) }
  fun export(uri: Uri?, mime: String) {
    val snapshot = pending ?: return
    if (uri == null) { pending = null; return }
    scope.launch {
      busy = true
      try {
        DocumentFiles.write(context, uri) { out ->
          val previousMetrics = snapshot.previous.metrics().associateBy { it.label }
          if (mime == "text/csv") CsvWriter.write(out, listOf("Metric", "Current Period", "Previous Period", "Change"),
            snapshot.current.metrics().map { metric -> listOf(metric.label, metric.value, previousMetrics[metric.label]?.value.orEmpty(), metric.comparison(previousMetrics[metric.label])) }.asSequence())
          else LocalPdfReport("Focusly Personal Review", "${snapshot.current.range.from} — ${snapshot.current.range.through}").use { pdf ->
            pdf.line("Compared with ${snapshot.previous.range.from} — ${snapshot.previous.range.through}")
            snapshot.current.metrics().forEach { metric -> pdf.heading(metric.label); pdf.line(metric.value); pdf.line("Previous: ${previousMetrics[metric.label]?.value.orEmpty()}", true); pdf.line(metric.comparison(previousMetrics[metric.label]), true) }
            snapshot.current.money.budgets.forEach { budget -> pdf.heading("${budget.month} full-month budget"); pdf.line(if (budget.limit > 0) "${FinanceMath.formatMoney(budget.spent)} spent; ${FinanceMath.formatMoney(budget.remaining)} remaining" else "Budget not set") }
            snapshot.current.extra.goals.forEach { goal -> pdf.heading(goal.name); pdf.line("${goal.end.toPlainString()} / ${goal.target.toPlainString()} (${decimal(goal.fraction * 100)}%); change ${goal.delta.toPlainString()} (${decimal(goal.pointsChange)} pp)") }
            pdf.line("Productivity score: tasks 40% (3/day cap), scheduled habit success 35%, focus 25% (90 min/day cap).", true)
            pdf.writeTo(out)
          }
        }
        result = uri to mime
      } catch (e: Exception) { if (e is CancellationException) throw e; error = e.message ?: "Could not export review" }
      finally { busy = false; pending = null }
    }
  }
  val csvExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { export(it, "text/csv") }
  val pdfExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { export(it, "application/pdf") }
  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item("header") { LifeHeader("Personal Reviews", onBack, "Refresh", vm::refresh) }
    item("period") { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Pill("Weekly", selected = period == "Week", onClick = { period = "Week" }); Pill("Monthly", selected = period == "Month", onClick = { period = "Month" }); DateButton(date, { dateText = it.toString() })
    } }
    item("range") { Text("$from — $through", color = Purple)
      if (comparison.loaded) Text("Compared with ${previous.range.from} — ${previous.range.through}. ${if (through >= LocalDate.now()) "This period is in progress; future days are excluded." else "Completed period."}", fontSize = 11.sp, color = TextMuted)
    }
    if (!comparison.loaded) item("loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
    else {
      item("trend") { AppCard(Modifier.fillMaxWidth()) {
        SectionLabel("Focus Trend"); Text("${current.core.focus.millis / 60000} min • ${InsightMath.change(current.core.focus.millis.toDouble(), previous.core.focus.millis.toDouble())}", style = MaterialTheme.typography.titleLarge)
        val points = remember(current) { ReviewMath.dailyChart(current.core.days, current.range.from, minOf(current.range.through, LocalDate.now())) }
        DailyFocusLine(points, Peach)
      } }
      items(metrics, key = { it.label }) { metric -> AppCard(Modifier.fillMaxWidth()) {
        Text(metric.label, color = TextMuted, fontSize = 12.sp); Text(metric.value, style = MaterialTheme.typography.titleLarge)
        Text("Previous: ${old[metric.label]?.value ?: "No record"}", color = TextMuted, fontSize = 11.sp)
        metric.comparison(old[metric.label]).takeIf(String::isNotBlank)?.let { Text(it, color = Purple, fontSize = 11.sp) }
        ReviewMetricChart(metric, old[metric.label])
        Text(reviewExplanation(metric), color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
      } }
      item("streak-change") { AppCard(Modifier.fillMaxWidth()) {
        SectionLabel("Streak Changes")
        Text("Focus: ${current.core.streakStart} → ${current.core.streak} days during this period", color = Purple)
        current.core.habitStreaks.take(5).forEach { Text("${it.name}: ${it.start} → ${it.current} · best ${it.longest}", fontSize = 12.sp, color = TextMuted) }
        Text("Habit streaks keep their original due-day and flexible-quota rules.", color = TextMuted, fontSize = 10.sp)
      } }
      items(current.money.budgets, key = { "budget_${it.month}" }) { budget -> AppCard(Modifier.fillMaxWidth()) {
        SectionLabel("${budget.month} Full-Month Budget")
        Text(if (budget.limit <= 0) "Budget not set" else "${FinanceMath.formatMoney(if (budget.remaining < 0) -budget.remaining else budget.remaining)} ${if (budget.remaining < 0) "over budget" else "remaining"}", color = if (budget.remaining < 0) Rose else Purple)
        if (budget.limit > 0) Text("${FinanceMath.formatMoney(budget.spent)} spent of ${FinanceMath.formatMoney(budget.limit)} · ${decimal(budget.spent * 100.0 / budget.limit)}% used", color = TextMuted, fontSize = 12.sp)
        Text("Uses all transactions in this calendar month, including spending outside the selected week.", color = TextMuted, fontSize = 10.sp)
      } }
      item("goals-header") { SectionLabel("Actual Goal Progress") }
      if (current.extra.goals.isEmpty()) item("no-goals") { Text("No goals existed by this period's end.", color = TextMuted, fontSize = 12.sp) }
      items(current.extra.goals, key = { "goal_${it.id}" }) { goal -> AppCard(Modifier.fillMaxWidth()) {
        Text(goal.name); Text("${goal.end.toPlainString()} / ${goal.target.toPlainString()} ${if (goal.type == "MONEY") "BDT" else goal.type.lowercase()}", color = Purple)
        LinearProgressIndicator(progress = { goal.fraction.toFloat() }, modifier = Modifier.fillMaxWidth(), color = Purple, trackColor = CardRaised)
        Text("${decimal(goal.fraction * 100)}% · change ${goal.delta.toPlainString()} (${String.format(Locale.US, "%+.1f", goal.pointsChange)} pp)", color = TextMuted, fontSize = 11.sp)
        Text("Historical values use recorded progress; percentages use the goal's current target.", color = TextMuted, fontSize = 10.sp)
      } }
      item("method") { AppCard(Modifier.fillMaxWidth()) {
        Text("How the productive day is chosen", color = Purple)
        Text("Completed tasks 40% (3/day cap), scheduled habit success 35%, actual work focus 25% (90-minute cap). Ties prefer more tasks, more focus, then the later date.", fontSize = 11.sp, color = TextMuted)
        Text("Private note bodies stay outside reviews. Financial values follow Finance authentication. Usage data depends on Android Usage Access and may be estimated.", fontSize = 11.sp, color = TextMuted)
      } }
      item("exports") { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ pending = comparison; csvExporter.launch("Focusly-$period-$from.csv") }, enabled = !busy) { Text("Export CSV") }
        Button({ pending = comparison; pdfExporter.launch("Focusly-$period-$from.pdf") }, enabled = !busy) { Text("Export PDF") }
      } }
    }
    if (busy) item("exporting") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
    error?.let { item("error") { Text(it, color = Rose) } }
  }
  result?.let { (uri, mime) -> AlertDialog(onDismissRequest = { result = null }, title = { Text("Review exported") }, text = { Text("Your report is ready in the selected destination.") },
    confirmButton = { TextButton({ result = null }) { Text("Done") } }, dismissButton = { Row {
      TextButton({ if (!DocumentFiles.open(context, uri, mime)) error = "No app can open this report format." }) { Text("Open") }
      TextButton({ runCatching { DocumentFiles.share(context, uri, mime) }.onFailure { error = "Sharing is unavailable on this device." } }) { Text("Share") }
    } }, containerColor = Card) }
}

@Composable
private fun ReviewMetricChart(metric: ReviewMetric, previous: ReviewMetric?) {
  val current = metric.number ?: return
  val prior = previous?.number
  if (!metric.rate && prior == null) return
  val maxValue = maxOf(kotlin.math.abs(current), kotlin.math.abs(prior ?: 0.0), 1.0)
  androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(104.dp).padding(vertical = 8.dp)) {
    if (metric.rate) {
      val diameter = size.height.coerceAtMost(size.width * .42f)
      val top = (size.height - diameter) / 2
      drawArc(Purple.copy(alpha = .22f), -90f, 360f, false,
        topLeft = androidx.compose.ui.geometry.Offset(0f, top), size = androidx.compose.ui.geometry.Size(diameter, diameter), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 18f))
      drawArc(Purple, -90f, (current.coerceIn(0.0, 100.0) * 3.6).toFloat(), false,
        topLeft = androidx.compose.ui.geometry.Offset(0f, top), size = androidx.compose.ui.geometry.Size(diameter, diameter), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 18f))
      val baseX = diameter + 24f
      drawLine(TextMuted.copy(alpha = .5f), androidx.compose.ui.geometry.Offset(baseX, size.height - 8f), androidx.compose.ui.geometry.Offset(size.width, size.height - 8f), 2f)
      drawLine(Purple, androidx.compose.ui.geometry.Offset(baseX, size.height - 8f), androidx.compose.ui.geometry.Offset(baseX + (size.width - baseX) * (current.coerceIn(0.0, 100.0) / 100.0).toFloat(), size.height - 8f), 8f)
    } else {
      val mid = size.width / 2
      val barW = (size.width * .14f).coerceAtLeast(18f)
      val usable = size.height - 18f
      val currentH = usable * (kotlin.math.abs(current) / maxValue).toFloat()
      val priorH = usable * (kotlin.math.abs(requireNotNull(prior)) / maxValue).toFloat()
      drawLine(TextMuted.copy(alpha = .4f), androidx.compose.ui.geometry.Offset(0f, size.height - 8f), androidx.compose.ui.geometry.Offset(size.width, size.height - 8f), 2f)
      drawRoundRect(TextMuted.copy(alpha = .55f), androidx.compose.ui.geometry.Offset(mid - barW - 5f, size.height - 8f - priorH), androidx.compose.ui.geometry.Size(barW, priorH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f))
      drawRoundRect(Purple, androidx.compose.ui.geometry.Offset(mid + 5f, size.height - 8f - currentH), androidx.compose.ui.geometry.Size(barW, currentH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f))
    }
  }
  Text(if (metric.rate) "Purple shows the share achieved. The pale arc shows the remainder." else "Grey · previous period     Purple · current period", color = TextMuted, fontSize = 10.sp)
}

private fun reviewExplanation(metric: ReviewMetric): String = when {
  metric.label.contains("habit", true) || metric.label.contains("streak", true) ->
    "This view summarizes consistency across the selected dates. Use the rate or streak alongside the previous period to see whether routines are becoming more reliable; a missed opportunity is counted only when the habit was due."
  metric.label.contains("task", true) || metric.label.contains("productive", true) ->
    "This compares the selected period with the one before it. Completed tasks reflect recorded completions, while the productive-day score combines task completion, scheduled habit success, and focus time to highlight days with balanced progress."
  metric.label.contains("focus", true) || metric.label.contains("pomodoro", true) ->
    "Focus time is based on recorded sessions within this date range. Compare the current and previous values to spot changes in deep-work time; the daily trend above shows how that time was distributed across the period."
  metric.label.contains("income", true) || metric.label.contains("expense", true) || metric.label.contains("budget", true) || metric.label.contains("saving", true) ->
    "Money totals include entries recorded during the selected dates and use the app’s finance records. The comparison helps show whether spending, income, or contributions changed; it does not represent bank balances or unrecorded transactions."
  metric.label.contains("goal", true) ->
    "Goal progress is calculated from the saved start and end values against the goal’s current target. The chart compares this period with the previous one, so progress can be tracked even when the target is not yet complete."
  metric.label.contains("screen", true) || metric.label.contains("app", true) ->
    "Usage figures depend on Android Usage Access and cover the selected period. They can help identify where device time went, but may be unavailable when permission is off or usage data is not provided by the device."
  else -> "This period value is shown alongside the previous period to make changes easy to spot. Read it with the selected date range in mind; the review includes recorded activity only and does not fill in missing entries."
}
