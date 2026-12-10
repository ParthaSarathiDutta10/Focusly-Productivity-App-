package com.focusly.app.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import com.focusly.app.feature.life.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.*
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal fun localDayClock(): Flow<LocalDate> = flow { while (true) { emit(LocalDate.now()); delay(60_000) } }.distinctUntilChanged()
internal fun localStamp(date: LocalDate) = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
data class StatsRange(val from: LocalDate = LocalDate.now(), val through: LocalDate = LocalDate.now(), val historyLimit: Int = 100, val page: Int = 0)
data class FocusTotals(val today: FocusSummary = FocusSummary(), val week: FocusSummary = FocusSummary(), val month: FocusSummary = FocusSummary())
data class FocusChartPoint(val label: String, val millis: Long)
data class FocusStats(val summary: FocusSummary = FocusSummary(), val days: List<FocusDay> = emptyList(),
  val streaks: FocusStreaks = FocusStreaks(0, 0), val heatmap: List<FocusDay> = emptyList(),
  val heatmapEnd: LocalDate = LocalDate.now(), val chart: List<FocusChartPoint> = emptyList(), val loaded: Boolean = false)
data class FocusHistory(val sessions: List<FocusSessionEntity> = emptyList(), val count: Int = 0)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FocusStatsViewModel @Inject constructor(db: FocuslyDatabase) : ViewModel() {
  val range = MutableStateFlow(StatsRange())
  private val dao = db.dao()
  private val today = localDayClock()
  val totals = today.flatMapLatest { day ->
    val end = localStamp(day.plusDays(1)); val week = day.minusDays((day.dayOfWeek.value - 1).toLong())
    combine(dao.focusSummary(localStamp(day), end), dao.focusSummary(localStamp(week), end), dao.focusSummary(localStamp(day.withDayOfMonth(1)), end)) { a, b, c -> FocusTotals(a, b, c) }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusTotals())
  val stats = combine(range, today) { range, today -> range to today }.flatMapLatest { (r, today) ->
    val cutoff = minOf(r.through, today); val end = localStamp(cutoff.plusDays(1))
    combine(dao.focusSummary(localStamp(r.from), end), dao.focusDays(localStamp(r.from), end),
      dao.focusDays(0, localStamp(today.plusDays(1))), dao.focusDays(localStamp(cutoff.minusDays(83)), end)) { summary, days, allDays, heatmap ->
      val chart = if (java.time.temporal.ChronoUnit.DAYS.between(r.from, r.through) <= 31) {
        ReviewMath.dailyChart(days, r.from, r.through).map { FocusChartPoint(it.first.dayOfMonth.toString(), it.second) }
      } else {
        val first = maxOf(YearMonth.from(r.from), YearMonth.from(r.through).minusMonths(11))
        val grouped = days.groupBy { YearMonth.parse(it.date.take(7)) }
        generateSequence(first) { it.plusMonths(1) }.takeWhile { it <= YearMonth.from(r.through) }.map {
          FocusChartPoint(it.format(DateTimeFormatter.ofPattern("MMM")), grouped[it].orEmpty().sumOf { it.millis })
        }.toList()
      }
      FocusStats(summary, days, InsightMath.streaks(allDays, today), heatmap, cutoff, chart, true)
    }
  }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusStats())
  val history = combine(range, today) { r, today -> r to today }.flatMapLatest { (r, today) ->
    val end = localStamp(minOf(r.through, today).plusDays(1))
    combine(dao.sessionPage(localStamp(r.from), end, 100, r.page * 100), dao.sessionCount(localStamp(r.from), end)) { records, count -> FocusHistory(records, count) }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusHistory())
}

@Composable
fun FocusStatsScreen(onBack: () -> Unit, onExport: () -> Unit, vm: FocusStatsViewModel = hiltViewModel()) {
  var period by rememberSaveable { mutableStateOf("Week") }
  var anchorText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
  val anchor = LocalDate.parse(anchorText)
  val from = when (period) { "Day" -> anchor; "Week" -> anchor.minusDays((anchor.dayOfWeek.value - 1).toLong()); "Month" -> anchor.withDayOfMonth(1); "Year" -> anchor.withDayOfYear(1); else -> LocalDate.of(1970, 1, 1) }
  val through = when (period) { "Day" -> anchor; "Week" -> from.plusDays(6); "Month" -> YearMonth.from(anchor).atEndOfMonth(); "Year" -> anchor.withMonth(12).withDayOfMonth(31); else -> LocalDate.now() }
  LaunchedEffect(from, through) { vm.range.value = StatsRange(from, through) }
  val stats by vm.stats.collectAsStateWithLifecycle(); val history by vm.history.collectAsStateWithLifecycle()
  val range by vm.range.collectAsStateWithLifecycle(); val totals by vm.totals.collectAsStateWithLifecycle()
  var cellDate by rememberSaveable { mutableStateOf<String?>(null) }
  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item("header") { LifeHeader("Focus Statistics", onBack, "Export", onExport) }
    item("totals") { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("Today" to totals.today, "Week" to totals.week, "Month" to totals.month).forEach { (label, total) -> AppCard(Modifier.weight(1f)) {
        Text(label, color = TextMuted, fontSize = 11.sp); Text("${total.millis / 60000}m", color = Purple, fontSize = 20.sp)
        Text("${total.completed} completed", fontSize = 10.sp, color = TextMuted)
      } }
    } }
    item("periods") { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("Day", "Week", "Month", "Year", "All Time").forEach { Pill(it, selected = period == it, onClick = { period = it }) }
    } }
    if (period != "All Time") item("date") { DateButton(anchor, { anchorText = it.toString() }, "Choose date · $anchor") }
    item("range") { Text("$from — $through", color = Purple, fontSize = 12.sp); Text("Work time is credited to its local completion date. Current periods are in progress.", color = TextMuted, fontSize = 11.sp) }
    if (!stats.loaded) item("loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
    item("summary") { AppCard(Modifier.fillMaxWidth()) {
      Text("${stats.summary.millis / 60000} minutes focused", style = MaterialTheme.typography.headlineSmall)
      Text("${stats.summary.completed} completed Pomodoros • ${stats.summary.interrupted} interrupted", color = TextMuted, fontSize = 12.sp)
      val total = stats.summary.completed + stats.summary.interrupted
      Text("Completion rate: ${if (total == 0) 0 else stats.summary.completed * 100 / total}%", color = Purple)
      Text("Average completed session: ${if (stats.summary.completed == 0) 0 else stats.summary.completedMillis / stats.summary.completed / 60000} min", fontSize = 12.sp)
      stats.days.maxByOrNull { it.millis }?.let { Text("Best day in this period: ${it.date} • ${it.millis / 60000} min", color = Peach, fontSize = 12.sp) }
    } }
    item("streaks") { AppCard(Modifier.fillMaxWidth()) {
      SectionLabel("All-Time Focus Rhythm")
      Text("${stats.streaks.current} day current streak • ${stats.streaks.longest} day longest streak")
      Text("At least one completed work session makes a successful day. Current streak ends today or yesterday; longest includes all recorded days.", fontSize = 11.sp, color = TextMuted)
    } }
    item("chart") { AppCard(Modifier.fillMaxWidth()) {
      SectionLabel(if (period == "All Time") "Last 12 Calendar Months" else "$period Focus Chart")
      InsightBars(stats.chart)
    } }
    item("heatmap") { AppCard(Modifier.fillMaxWidth()) {
      SectionLabel("12-Week Heatmap · ending ${stats.heatmapEnd}")
      val values = remember(stats.heatmap) { stats.heatmap.associateBy { it.date } }; val first = stats.heatmapEnd.minusDays(83)
      repeat(12) { week -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) { repeat(7) { day ->
        val date = first.plusDays((week * 7 + day).toLong()); val value = values[date.toString()]?.millis ?: 0
        Box(Modifier.weight(1f).height(20.dp).background(Purple.copy(alpha = if (value == 0L) .07f else ((value / 60000f) / 90).coerceIn(.25f, 1f)), RoundedCornerShape(3.dp)).clickable { cellDate = date.toString() })
      } } }
      Text("The heatmap queries all 84 displayed dates independently of the selected chart period. Tap a date for its work total.", fontSize = 10.sp, color = TextMuted)
    } }
    item("history") { SectionLabel("Session History · ${history.count}") }
    if (history.count == 0) item("empty") { Text("No focus sessions were recorded in this period.", color = TextMuted) }
    items(history.sessions, key = { it.id }) { session -> AppCard(Modifier.fillMaxWidth()) {
      Text("${session.type.lowercase().replaceFirstChar(Char::uppercase)} • ${session.actualDurationMillis / 60000} min")
      Text("${Instant.ofEpochMilli(session.startedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))} → ${Instant.ofEpochMilli(session.completedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))}", color = TextMuted, fontSize = 11.sp)
      Text("${session.status.lowercase()} • Planned ${session.plannedDurationMillis / 60000} min", fontSize = 11.sp, color = Peach)
    } }
    if (history.count > 100) item("paging") { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      TextButton({ vm.range.update { it.copy(page = (it.page - 1).coerceAtLeast(0)) } }, enabled = range.page > 0) { Text("Previous") }
      Text("Page ${range.page + 1}", color = TextMuted)
      TextButton({ vm.range.update { it.copy(page = it.page + 1) } }, enabled = (range.page + 1) * 100 < history.count) { Text("Load next") }
    } }
  }
  cellDate?.let { day -> val total = stats.heatmap.firstOrNull { it.date == day }
    AlertDialog(onDismissRequest = { cellDate = null }, title = { Text(day) }, text = { Text("${(total?.millis ?: 0) / 60000} work minutes • ${total?.completed ?: 0} completed Pomodoros") },
      confirmButton = { TextButton({ cellDate = null; anchorText = day; period = "Day" }) { Text("View sessions") } }, dismissButton = { TextButton({ cellDate = null }) { Text("Done") } }, containerColor = Card)
  }
}
