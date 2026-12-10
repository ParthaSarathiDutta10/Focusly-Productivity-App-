package com.focusly.app.feature.habits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusly.app.core.database.HabitEntity
import com.focusly.app.core.database.HabitEntryEntity
import com.focusly.app.core.designsystem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.math.sqrt

private data class DetailAnalytics(
  val dates:List<LocalDate> = emptyList(),val values:List<Double> = emptyList(),
  val buckets:List<HabitBucket> = emptyList(),val runs:List<HabitStreak> = emptyList(),
)
@Composable
internal fun HabitDetailScreen(habit: HabitEntity, state: HabitUiState, vm: HabitsViewModel) {
  val today = LocalDate.now()
  val color = Color(habit.colorArgb)
  val entries = state.entriesFor(habit.id)
  val overview = state.overviews.getValue(habit.id)
  val analytics by produceState(DetailAnalytics(),habit,entries,today,state.local.scorePeriod,state.local.historyPeriod) {
    value=withContext(Dispatchers.Default) {
      val dates=HabitCalculations.graphDates(habit,today,state.local.scorePeriod)
      DetailAnalytics(dates,dates.map { HabitCalculations.score(habit,entries,it) },
        HabitCalculations.history(habit,entries,today,state.local.historyPeriod),
        HabitCalculations.streaks(habit,entries,today).sortedByDescending {it.length}.take(5))
    }
  }
  var options by remember { mutableStateOf(false) }
  var deleteDialog by remember { mutableStateOf(false) }
  var archiveDialog by remember { mutableStateOf(false) }
  Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(15.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.weight(1f)) {
        HabitInternalHeader(
          habit.name,
          if (habit.type == "MEASURABLE") "MEASURABLE" else "DAILY RITUAL",
          vm::back,
        )
      }
      IconButton({ vm.edit(habit) }, Modifier.size(34.dp)) {
        Icon(Icons.Outlined.Edit, "Edit habit", tint = color)
      }
      Box {
        IconButton({ options = true }, Modifier.size(30.dp)) {
          Icon(Icons.Outlined.MoreVert, "Habit options", tint = TextMuted)
        }
        DropdownMenu(options, { options = false }) {
          DropdownMenuItem(
            text = { Text(if (habit.archived) "Restore habit" else "Archive habit") },
            onClick = {
              options = false
              archiveDialog = true
            },
          )
          DropdownMenuItem(
            text = { Text("Permanently delete", color = Rose) },
            onClick = {
              options = false
              deleteDialog = true
            },
          )
        }
      }
    }
    if (habit.question.isNotBlank()) Text(habit.question, color = TextPrimary, fontSize = 14.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Pill(HabitCalculations.frequencyLabel(habit), color)
      habit.reminderMinutes?.let { Pill(habitTime(it), color) } ?: Pill("Reminder off", TextMuted)
    }
    if (habit.archived)
      Text("Archived · Restore this habit to resume reminders.", color = Peach, fontSize = 12.sp)
    if (habit.type == "MEASURABLE") MeasurableHero(habit, state, overview.currentStreak, vm)
    else
      HabitPanel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Pill("${overview.currentStreak}-DAY STREAK", color)
          Spacer(Modifier.weight(1f))
          Pill(
            if (state.entry(habit.id, today)?.booleanValue == true) "✓ Done today" else "Log today",
            color,
            true,
            { vm.showLog(habit, today) },
          )
        }
        Spacer(Modifier.height(12.dp))
        Text(
          habit.question.ifBlank { "Small steps daily create effortless momentum." },
          color = TextPrimary,
          fontSize = 17.sp,
          lineHeight = 24.sp,
        )
        Text(
          "${HabitCalculations.frequencyLabel(habit)} · ${habit.reminderMinutes?.let(::habitTime) ?: "No reminder set"}",
          color = TextMuted,
          fontSize = 11.sp,
        )
      }
    HabitPanel {
      SectionLabel("Overview")
      Spacer(Modifier.height(12.dp))
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(Modifier.size(75.dp), contentAlignment = Alignment.Center) {
          HabitRing(overview.score.toFloat() / 100, color, Modifier.fillMaxSize())
          Text(
            "${overview.score.toInt()}%",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
          )
        }
        HabitMetric("Month", signedPercent(overview.monthChange), color)
        HabitMetric("Year", signedPercent(overview.yearChange), color)
        HabitMetric("Total", overview.total.toString(), color)
      }
    }
    if (habit.type == "MEASURABLE") HabitTargetBars(habit, entries, today)
    HabitPanel {
      ChartHeader(
        "Completion Score",
        state.local.scorePeriod,
        listOf("Week", "Month", "Quarter", "Year", "All"),
      ) {
        vm.period(true, it)
      }
      Text(
        "Successful scheduled occurrences / elapsed opportunities",
        color = TextMuted,
        fontSize = 10.sp,
      )
      val dates = analytics.dates
      val values = analytics.values
      Row(Modifier.fillMaxWidth().height(145.dp)) {
        Column(
          Modifier.fillMaxHeight().padding(top = 10.dp, bottom = 8.dp),
          verticalArrangement = Arrangement.SpaceBetween,
        ) {
          listOf("100%", "75%", "50%", "25%", "0%").forEach {
            Text(it, color = TextMuted, fontSize = 8.sp)
          }
        }
        Spacer(Modifier.width(8.dp))
        HabitLineChart(values, color, Modifier.weight(1f).fillMaxHeight())
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
          dates.firstOrNull()?.format(DateTimeFormatter.ofPattern("d MMM")) ?: "",
          color = TextMuted,
          fontSize = 9.sp,
        )
        Text("Today", color = color, fontSize = 9.sp)
      }
    }
    HabitPanel {
      ChartHeader(
        "History",
        state.local.historyPeriod,
        listOf("Day", "Week", "Month", "Quarter", "Year"),
      ) {
        vm.period(false, it)
      }
      Text(
        if (habit.type == "MEASURABLE") "Actual recorded ${habit.unit}"
        else "Successful occurrences",
        color = TextMuted,
        fontSize = 10.sp,
      )
      val buckets = analytics.buckets
      HabitHistoryBars(buckets, color)
    }
    HabitHistoricalCalendar(habit, entries, today, vm)
    HabitPanel {
      SectionLabel("Streak & Momentum")
      Text(
        if (HabitCalculations.flexible(habit)) "Streaks count completed schedule periods"
        else "Non-scheduled days preserve your streak",
        color = TextMuted,
        fontSize = 10.sp,
      )
      Spacer(Modifier.height(12.dp))
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricTile("Current run", overview.currentStreak.toString(), color, Modifier.weight(1f))
        MetricTile("All-time best", overview.bestStreak.toString(), color, Modifier.weight(1f))
      }
      Spacer(Modifier.height(14.dp))
      Text("Best Streaks", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
      val runs =
        analytics.runs
      if (runs.isEmpty())
        Text(
          "Your first successful log starts a streak.",
          color = TextMuted,
          fontSize = 11.sp,
          modifier = Modifier.padding(top = 9.dp),
        )
      runs.forEach { run ->
        Column(Modifier.padding(top = 11.dp)) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
              run.start.format(DateTimeFormatter.ofPattern("d MMM yy")),
              color = TextMuted,
              fontSize = 9.sp,
            )
            Text("${run.length}", color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
              run.end.format(DateTimeFormatter.ofPattern("d MMM yy")),
              color = TextMuted,
              fontSize = 9.sp,
            )
          }
          Spacer(Modifier.height(4.dp))
          LinearProgressIndicator(
            progress = {
              (run.length.toFloat() / overview.bestStreak.coerceAtLeast(1)).coerceIn(0f, 1f)
            },
            color = color,
            trackColor = Bg,
            modifier = Modifier.fillMaxWidth().height(7.dp),
          )
        }
      }
    }
    HabitFrequencyChart(habit, entries, today)
    HabitPanel {
      SectionLabel("Session Logs & Context")
      if (entries.isEmpty())
        Text("Log a day to begin your history.", color = TextMuted, fontSize = 12.sp)
      entries
        .sortedByDescending { it.localDate }
        .take(12)
        .forEach { entry ->
          val date = LocalDate.parse(entry.localDate)
          Row(
            Modifier.fillMaxWidth().clickable { vm.showLog(habit, date) }.padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              if (HabitCalculations.successful(habit, entry)) Icons.Outlined.CheckCircle
              else Icons.Outlined.History,
              null,
              tint = if (HabitCalculations.successful(habit, entry)) color else TextMuted,
              modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
              Text(
                date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")),
                color = TextPrimary,
                fontSize = 12.sp,
              )
              Text(
                entry.note.ifBlank { "Tap to edit this entry" },
                color = TextMuted,
                fontSize = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Text(
              if (habit.type == "MEASURABLE")
                "${entry.numericValue?.let(::formatHabitNumber) ?: "—"} ${habit.unit}"
              else if (entry.booleanValue == true) "Success" else "Fail",
              color = color,
              fontSize = 11.sp,
            )
          }
        }
    }
    if (habit.notes.isNotBlank())
      HabitPanel {
        SectionLabel("Habit Notes")
        Text(habit.notes, color = TextMuted, fontSize = 12.sp)
      }
    PrimaryButton(
      "Log Today",
      { vm.showLog(habit, today) },
      modifier = Modifier.fillMaxWidth(),
      color = color,
    )
    Spacer(Modifier.height(16.dp))
  }
  if (deleteDialog)
    AlertDialog(
      onDismissRequest = { deleteDialog = false },
      title = { Text("Permanently delete habit?") },
      text = {
        Text(
          "This removes ${habit.name} and every entry in its history from this device. Archiving keeps your history."
        )
      },
      confirmButton = {
        TextButton({
          deleteDialog = false
          vm.delete(habit)
        }) {
          Text("Delete habit and history", color = Rose)
        }
      },
      dismissButton = { TextButton({ deleteDialog = false }) { Text("Cancel") } },
      containerColor = Card,
    )
  if (archiveDialog)
    AlertDialog(
      onDismissRequest = { archiveDialog = false },
      title = { Text(if (habit.archived) "Restore habit?" else "Archive habit?") },
      text = {
        Text(
          if (habit.archived)
            "Your habit will appear in active habits again. Saved reminder settings will resume."
          else "Your history stays saved. Reminders stop and this habit moves to Archived habits."
        )
      },
      confirmButton = {
        TextButton({
          archiveDialog = false
          vm.archive(habit)
        }) {
          Text(if (habit.archived) "Restore" else "Archive")
        }
      },
      dismissButton = { TextButton({ archiveDialog = false }) { Text("Cancel") } },
      containerColor = Card,
    )
}

private fun signedPercent(value: Double) = "${if(value>=0) "+" else ""}${value.roundToInt()}%"

@Composable
private fun HabitMetric(label: String, value: String, color: Color) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, color = color, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    Text(label, color = TextMuted, fontSize = 10.sp)
  }
}

@Composable
private fun MetricTile(label: String, value: String, color: Color, modifier: Modifier) {
  Column(modifier.background(Bg, RoundedCornerShape(10.dp)).padding(12.dp)) {
    Text(label, color = TextMuted, fontSize = 10.sp)
    Text(value, color = color, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
internal fun HabitRing(progress: Float, color: Color, modifier: Modifier) {
  Canvas(modifier.padding(7.dp)) {
    drawArc(CardRaised, -90f, 360f, false, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
    drawArc(
      color,
      -90f,
      360f * progress.coerceIn(0f, 1f),
      false,
      style = Stroke(7.dp.toPx(), cap = StrokeCap.Round),
    )
  }
}

@Composable
private fun MeasurableHero(
  habit: HabitEntity,
  state: HabitUiState,
  streak: Int,
  vm: HabitsViewModel,
) {
  val today = LocalDate.now()
  val entry = state.entry(habit.id, today)
  val actual = entry?.numericValue ?: 0.0
  val color = Color(habit.colorArgb)
  HabitPanel {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Pill("🔥 $streak-day streak", Peach)
      Pill(
        if (HabitCalculations.successful(habit, entry)) "Target met" else targetDescription(habit),
        color,
      )
    }
    Spacer(Modifier.height(14.dp))
    Box(
      Modifier.size(174.dp).align(Alignment.CenterHorizontally),
      contentAlignment = Alignment.Center,
    ) {
      HabitRing(
        if (habit.targetValue > 0) (actual / habit.targetValue).toFloat()
        else if (HabitCalculations.successful(habit, entry)) 1f else 0f,
        color,
        Modifier.fillMaxSize(),
      )
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
          Text(
            formatHabitNumber(actual),
            color = TextPrimary,
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
          )
          Text(
            " / ${formatHabitNumber(habit.targetValue)}",
            color = TextMuted,
            fontSize = 16.sp,
            modifier = Modifier.padding(bottom = 8.dp),
          )
        }
        Text(
          "${habit.unit.uppercase()} TODAY",
          color = color,
          fontSize = 10.sp,
          letterSpacing = 1.sp,
        )
        Pill(
          if (entry == null) "No entry yet"
          else if (HabitCalculations.successful(habit, entry)) "Success" else "In progress",
          color,
        )
      }
    }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
      listOf(
          (habit.targetValue / 9).coerceAtLeast(1.0).roundToInt(),
          (habit.targetValue / 3).coerceAtLeast(1.0).roundToInt(),
          (habit.targetValue * 2 / 3).coerceAtLeast(1.0).roundToInt(),
        )
        .distinct()
        .forEach { increment ->
          Column(
            Modifier.weight(1f)
              .background(Bg, RoundedCornerShape(10.dp))
              .clickable {
                vm.showLog(habit, today)
                vm.saveLog(
                  numeric = formatHabitNumber(actual + increment),
                  note = entry?.note ?: "",
                )
              }
              .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              "+$increment",
              color = TextPrimary,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
            )
            Text(habit.unit, color = TextMuted, fontSize = 9.sp)
          }
        }
      Column(
        Modifier.weight(1f)
          .background(Bg, RoundedCornerShape(10.dp))
          .clickable { vm.showLog(habit, today) }
          .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(Icons.Outlined.AddCircleOutline, null, tint = color, modifier = Modifier.size(18.dp))
        Text("Custom", color = TextMuted, fontSize = 9.sp)
      }
    }
    val records = state.entriesFor(habit.id).filter { it.localDate == today.toString() }
    if (records.isNotEmpty()) {
      Spacer(Modifier.height(12.dp))
      Text("Today's record", color = TextMuted, fontSize = 10.sp)
      Text(
        records.first().note.ifBlank { "${formatHabitNumber(actual)} ${habit.unit} recorded" },
        color = TextPrimary,
        fontSize = 12.sp,
      )
    }
  }
}

@Composable
private fun HabitTargetBars(habit: HabitEntity, entries: List<HabitEntryEntity>, today: LocalDate) {
  val color = Color(habit.colorArgb)
  HabitPanel {
    SectionLabel("Target Summary")
    Text("Actual / configured period target · ${habit.unit}", color = TextMuted, fontSize = 10.sp)
    Spacer(Modifier.height(12.dp))
    HabitCalculations.targetSummaries(habit, entries, today).forEach { summary ->
      Column(Modifier.padding(bottom = 11.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(summary.label, color = TextMuted, fontSize = 11.sp)
          Text(
            "${formatHabitNumber(summary.actual)} / ${formatHabitNumber(summary.target)}",
            color = color,
            fontSize = 11.sp,
          )
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
          progress = {
            if (summary.target > 0) (summary.actual / summary.target).toFloat().coerceIn(0f, 1f)
            else 0f
          },
          color = color,
          trackColor = Bg,
          modifier = Modifier.fillMaxWidth().height(6.dp),
        )
      }
    }
  }
}

@Composable
private fun ChartHeader(
  title: String,
  period: String,
  options: List<String>,
  onPeriod: (String) -> Unit,
) {
  var open by remember { mutableStateOf(false) }
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(
      title,
      color = TextPrimary,
      fontWeight = FontWeight.SemiBold,
      fontSize = 15.sp,
      modifier = Modifier.weight(1f),
    )
    Box {
      Pill("$period ▾", Purple, false, { open = true })
      DropdownMenu(open, { open = false }) {
        options.forEach { option ->
          DropdownMenuItem(
            text = { Text(option) },
            onClick = {
              onPeriod(option)
              open = false
            },
          )
        }
      }
    }
  }
}

@Composable
private fun HabitHistoryBars(buckets: List<HabitBucket>, color: Color) {
  val maximum = (buckets.maxOfOrNull { it.value } ?: 0.0).coerceAtLeast(1.0)
  Row(
    Modifier.fillMaxWidth().height(160.dp).padding(top = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    verticalAlignment = Alignment.Bottom,
  ) {
    buckets.forEach { bucket ->
      Column(
        Modifier.weight(1f).fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
      ) {
        if (bucket.value > 0)
          Text(formatHabitNumber(bucket.value), color = color, fontSize = 8.sp, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Box(
          Modifier.fillMaxWidth(.8f)
            .height((110 * (bucket.value / maximum)).dp.coerceAtLeast(3.dp))
            .background(
              if (bucket.value > 0) color else CardRaised,
              RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp),
            )
        )
        Spacer(Modifier.height(6.dp))
        Text(bucket.label, color = TextMuted, fontSize = 8.sp, maxLines = 1)
      }
    }
  }
}

@Composable
private fun HabitHistoricalCalendar(
  habit: HabitEntity,
  entries: List<HabitEntryEntity>,
  today: LocalDate,
  vm: HabitsViewModel,
) {
  val color = Color(habit.colorArgb)
  val byDate = entries.associateBy { it.localDate }
  var monthOffset by remember(habit.id) { mutableIntStateOf(0) }
  HabitPanel {
    SectionLabel("Activity Matrix", "Edit log", { vm.showLog(habit, stateDateForEdit(today)) })
    Text("Tap any past date to edit its entry", color = TextMuted, fontSize = 10.sp)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      IconButton({ monthOffset -= 5 }, Modifier.size(28.dp)) {
        Icon(Icons.Outlined.ChevronLeft, "Earlier months", tint = TextMuted)
      }
      Text(
        "5-month habit rhythm",
        color = TextMuted,
        fontSize = 10.sp,
        modifier = Modifier.weight(1f),
      )
      IconButton(
        { monthOffset = (monthOffset + 5).coerceAtMost(0) },
        Modifier.size(28.dp),
        enabled = monthOffset < 0,
      ) {
        Icon(Icons.Outlined.ChevronRight, "Later months", tint = TextMuted)
      }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
      (4 downTo 0).forEach { back ->
        val month = YearMonth.from(today).plusMonths((monthOffset - back).toLong())
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
          Text(month.month.name.take(3), color = TextMuted, fontSize = 9.sp)
          Text(month.year.toString(), color = TextMuted.copy(alpha = .6f), fontSize = 7.sp)
          Spacer(Modifier.height(6.dp))
          val first = month.atDay(1)
          val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
          repeat(6) { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              repeat(7) { day ->
                val date = start.plusDays((week * 7 + day).toLong())
                val inside = YearMonth.from(date) == month
                val entry = byDate[date.toString()]
                val success = HabitCalculations.successful(habit, entry)
                Box(
                  Modifier.weight(1f)
                    .aspectRatio(1f)
                    .background(
                      if (!inside || date > today) Color.Transparent
                      else if (success) color
                      else if (entry != null) Rose.copy(alpha = .25f) else CardRaised,
                      RoundedCornerShape(1.dp),
                    )
                    .then(
                      if (inside && date <= today) Modifier.clickable { vm.showLog(habit, date) }
                      else Modifier
                    )
                )
              }
            }
            Spacer(Modifier.height(2.dp))
          }
        }
      }
    }
    Spacer(Modifier.height(10.dp))
    Row(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.End,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("No entry", color = TextMuted, fontSize = 8.sp)
      Spacer(Modifier.width(5.dp))
      Box(Modifier.size(9.dp).background(CardRaised))
      Spacer(Modifier.width(12.dp))
      Text("Success", color = TextMuted, fontSize = 8.sp)
      Spacer(Modifier.width(5.dp))
      Box(Modifier.size(9.dp).background(color))
    }
  }
}

private fun stateDateForEdit(today: LocalDate) = today

@Composable
private fun HabitFrequencyChart(
  habit: HabitEntity,
  entries: List<HabitEntryEntity>,
  today: LocalDate,
) {
  val color = Color(habit.colorArgb)
  val months = (4 downTo 0).map { YearMonth.from(today).minusMonths(it.toLong()) }
  val successful =
    entries.filter { HabitCalculations.successful(habit, it) }.map { LocalDate.parse(it.localDate) }
  val counts =
    months.map { month ->
      (1..7).map { day ->
        successful.count { YearMonth.from(it) == month && it.dayOfWeek.value == day }
      }
    }
  val maximum = counts.flatten().maxOrNull()?.coerceAtLeast(1) ?: 1
  HabitPanel {
    SectionLabel("Frequency")
    Text("Successful days by weekday and month", color = TextMuted, fontSize = 10.sp)
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth()) {
      Column(Modifier.width(32.dp)) {
        Text("", fontSize = 9.sp)
        Spacer(Modifier.height(6.dp))
        (1..7).forEach { day ->
          Box(Modifier.height(25.dp), contentAlignment = Alignment.CenterStart) {
            Text(DayOfWeek.of(day).name.take(3), color = TextMuted, fontSize = 9.sp)
          }
        }
      }
      months.forEachIndexed { index, month ->
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
          Text(month.month.name.take(3), color = TextMuted, fontSize = 9.sp)
          Spacer(Modifier.height(6.dp))
          (1..7).forEach { day ->
            val count = counts[index][day - 1]
            Box(Modifier.height(25.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
              Box(
                Modifier.size(
                    if (count == 0) 4.dp else (7 + sqrt(count.toDouble() / maximum) * 15).dp
                  )
                  .background(if (count == 0) CardRaised else color, CircleShape)
              )
              if (count > 0)
                Text(count.toString(), color = Bg, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
    Spacer(Modifier.height(9.dp))
    Text("Bubble size represents successful recorded dates.", color = TextMuted, fontSize = 9.sp)
  }
}
