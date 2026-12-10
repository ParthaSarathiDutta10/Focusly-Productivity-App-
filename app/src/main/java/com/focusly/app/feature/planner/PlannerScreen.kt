package com.focusly.app.feature.planner

import android.app.TimePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.database.PlannerEntryEntity
import com.focusly.app.core.designsystem.*
import com.focusly.app.feature.life.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
fun PlannerScreen(onBack: () -> Unit, onNavigate: (String) -> Unit, calendar: Boolean = false, vm: PlannerViewModel = hiltViewModel()) {
  var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
  val date = LocalDate.parse(dateText)
  var mode by rememberSaveable { mutableStateOf(if (calendar) "Month" else "Day") }
  var filter by rememberSaveable { mutableStateOf("All") }
  LaunchedEffect(Unit) { if (filter == "Journal") filter = "All" }
  val range = PlannerMath.range(date, mode)
  LaunchedEffect(range, date) { vm.range.value = range; vm.selectedDate.value = date }
  val records by vm.items.collectAsStateWithLifecycle()
  val unscheduled by vm.unscheduled.collectAsStateWithLifecycle()
  val suggestions by vm.suggestions.collectAsStateWithLifecycle()
  val bedtime by vm.bedtime.collectAsStateWithLifecycle()
  val error by vm.error.collectAsStateWithLifecycle()
  var dialog by remember { mutableStateOf(false) }
  var initial by remember { mutableStateOf<PlannerEntryEntity?>(null) }
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val visible = remember(records, filter) { records.filter { filter == "All" || it.kind == filter || filter == "Goals" && it.kind in setOf("Goal", "Milestone") } }
  val label = when (mode) {
    "Month" -> date.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    "Week" -> "${range.from.format(DateTimeFormatter.ofPattern("MMM d"))} – ${range.through.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}"
    else -> date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy"))
  }
  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item("header") { LifeHeader(if (calendar) "Unified Calendar" else "Daily Planner", onBack, "+ Add", { initial = null; dialog = true }) }
    item("date") { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
      IconButton({ dateText = PlannerMath.move(date, mode, -1).toString() }) { Icon(Icons.Outlined.ChevronLeft, "Previous period") }
      DateButton(date, { dateText = it.toString() }, label)
      IconButton({ dateText = PlannerMath.move(date, mode, 1).toString() }) { Icon(Icons.Outlined.ChevronRight, "Next period") }
    } }
    item("modes") { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("Month", "Week", "Day").forEach { Pill(it, selected = mode == it, onClick = { mode = it }) }
      Pill("Today", onClick = { dateText = LocalDate.now().toString() })
    } }
    if (mode == "Month") item("calendar") { MonthGrid(date, records.map { it.date }.toSet()) { dateText = it.toString(); mode = "Day" } }
    if (mode == "Week") item("week") { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
      (0..6).forEach { offset -> val day = range.from.plusDays(offset.toLong())
        Pill(day.format(DateTimeFormatter.ofPattern("EEE d")), selected = day == date, onClick = { dateText = day.toString(); mode = "Day" })
      }
    } }
    item("filters") { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("All", "Task", "Habit", "Focus", "Finance", "Goals", "Sleep", "Plan").forEach { value -> Pill(value, selected = filter == value, onClick = { filter = value }) }
    } }
    item("pulse") { AppCard(Modifier.fillMaxWidth()) {
      SectionLabel(if (mode == "Day") "Daily Pulse" else "$mode Pulse")
      val actionable = records.filter { it.kind != "Sleep" }
      Text("${actionable.count { it.complete }} of ${actionable.size} local items completed", color = TextMuted)
      LinearProgressIndicator(progress = { if (actionable.isEmpty()) 0f else actionable.count { it.complete }.toFloat() / actionable.size },
        modifier = Modifier.fillMaxWidth(), color = Purple, trackColor = CardRaised)
      Text("Calendar records stay in their original task, habit, focus, finance, and goal modules.", fontSize = 11.sp, color = TextMuted)
    } }
    if (visible.isEmpty()) item("empty") { EmptyState("Space for what matters", "Add a plan or schedule a task for this date.", "Quick Add", { initial = null; dialog = true }) }
    val sections = if (calendar && mode == "Day") visible.groupBy { if (it.kind == "Milestone") "Goal" else it.kind }.toSortedMap()
      else mapOf("" to visible)
    sections.forEach { (kind, rows) ->
    if (kind.isNotBlank()) item("module_$kind") { SectionLabel(kind) }
    items(rows, key = { it.key }) { item -> AppCard(Modifier.fillMaxWidth()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (item.kind in setOf("Task", "Plan")) Checkbox(item.complete, { vm.toggle(item) })
        else Icon(if (item.complete) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = Purple)
        Column(Modifier.weight(1f).padding(start = 7.dp)) {
          Text(item.title)
          Text("${item.date} • ${item.time?.let(::clockLabel) ?: "Any time"} • ${item.kind}", fontSize = 11.sp, color = TextMuted)
        }
        IconButton({ if (item.kind == "Plan") scope.launch { initial = vm.manual(item.id); dialog = true } else onNavigate(item.route) }) { Icon(Icons.Outlined.ChevronRight, "Open ${item.kind}") }
      }
      if (item.detail.isNotBlank()) Text(item.detail, fontSize = 11.sp, color = TextMuted)
      if (item.kind == "Plan" && item.title.contains("focus", true)) TextButton({ vm.startBlock(item.durationMinutes); onNavigate("focus") }) { Text("Start Focus Session") }
    } }
    }
    if (mode == "Day") {
      item("bedtime") { TextButton({ TimePickerDialog(context, { _, h, m -> vm.setBedtime(h * 60 + m) }, bedtime / 60, bedtime % 60, true).show() }) { Text("Bedtime plan · ${clockLabel(bedtime)} · Change") } }
      if (unscheduled.isNotEmpty()) item("unscheduled") { AppCard(Modifier.fillMaxWidth()) {
        SectionLabel("Unscheduled Tasks", "View all", { onNavigate("tasks") })
        unscheduled.take(8).forEach { task -> Row(verticalAlignment = Alignment.CenterVertically) {
          Text(task.title, Modifier.weight(1f), fontSize = 13.sp)
          TextButton({ val next = vm.freeSlot(date) ?: (LocalTime.now().hour * 60 + LocalTime.now().minute).coerceIn(0, 1439)
            TimePickerDialog(context, { _, h, m -> vm.scheduleTask(task.id, date, h * 60 + m) }, next / 60, next % 60, true).show()
          }) { Text("Schedule") }
        } }
        Text("Suggested times avoid timed tasks, habit reminders and planned focus blocks. Untimed records do not reserve a time slot.", color = TextMuted, fontSize = 10.sp)
      } }
      items(suggestions, key = { "suggestion_${it.id}" }) { suggestion -> AppCard(Modifier.fillMaxWidth()) {
        Text("SMART SUGGESTION", color = Purple, fontSize = 11.sp)
        Text(suggestion.title, style = MaterialTheme.typography.titleMedium)
        Text(suggestion.detail, color = TextMuted, fontSize = 12.sp)
        suggestion.slotMinutes?.let { Text("Available at ${clockLabel(it)}", color = Peach, fontSize = 12.sp) }
        Row { TextButton({ vm.dismiss(suggestion) }) { Text("Dismiss for today") }
          TextButton({ if (suggestion.slotMinutes != null) {
            initial = PlannerEntryEntity(title = "Focus: ${unscheduled.firstOrNull()?.title ?: "Deep Work"}", date = date.toString(), timeMinutes = suggestion.slotMinutes, durationMinutes = 25)
            dialog = true
          } else onNavigate(suggestion.route) }) { Text(if (suggestion.slotMinutes != null) "Add focus block" else "Open") }
        }
      } }
    }
    error?.let { item("error") { Text(it, color = Rose) } }
  }
  if (dialog) PlanEditor(initial, date, vm.freeSlot(date, initial?.durationMinutes ?: 30), { dialog = false }, { vm.save(it) { dialog = false } }, { vm.delete(it); dialog = false })
}

private fun clockLabel(minutes: Int) = String.format(java.util.Locale.US, "%02d:%02d", minutes / 60, minutes % 60)
@Composable private fun MonthGrid(date: LocalDate, marked: Set<LocalDate>, onSelect: (LocalDate) -> Unit) {
  val first = date.withDayOfMonth(1); val offset = first.dayOfWeek.value - 1
  val weeks = (offset + date.lengthOfMonth() + 6) / 7
  AppCard(Modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth()) { listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, Modifier.weight(1f), fontSize = 10.sp, color = TextMuted, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
    repeat(weeks) { week -> Row(Modifier.fillMaxWidth()) { repeat(7) { day ->
      val number = week * 7 + day - offset + 1
      if (number in 1..date.lengthOfMonth()) {
        val current = first.withDayOfMonth(number)
        Column(Modifier.weight(1f).background(if (current == date) Purple.copy(alpha = .14f) else Color.Transparent, RoundedCornerShape(8.dp))
          .clickable { onSelect(current) }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
          Text("$number", color = if (current == date) Purple else TextPrimary)
          Text(if (current in marked) "•" else " ", fontSize = 9.sp, color = Purple)
        }
      } else Spacer(Modifier.weight(1f))
    } } }
  }
}
@Composable private fun PlanEditor(initial: PlannerEntryEntity?, date: LocalDate, proposedTime: Int?, onDismiss: () -> Unit,
  onSave: (PlannerEntryEntity) -> Unit, onDelete: (Long) -> Unit) {
  var title by remember { mutableStateOf(initial?.title ?: "") }; var notes by remember { mutableStateOf(initial?.notes ?: "") }
  var day by remember { mutableStateOf(LocalDate.parse(initial?.date ?: date.toString())) }
  var time by remember { mutableStateOf(initial?.timeMinutes ?: proposedTime) }
  var duration by remember { mutableStateOf((initial?.durationMinutes ?: 30).toString()) }; val context = LocalContext.current
  val minutes = duration.toIntOrNull(); val valid = title.isNotBlank() && minutes != null && minutes in 1..1440
  AlertDialog(onDismissRequest = onDismiss, title = { Text(if (initial == null || initial.id == 0L) "New Plan" else "Edit Plan") }, text = {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(title, { title = it }, label = { Text("Plan title") }); DateButton(day, { day = it })
      TextButton({ val next = time ?: (LocalTime.now().hour * 60 + LocalTime.now().minute)
        TimePickerDialog(context, { _, h, m -> time = h * 60 + m }, next / 60, next % 60, true).show()
      }) { Text(time?.let(::clockLabel) ?: "Set time") }
      TextButton({ time = null }) { Text("Any time") }
      OutlinedTextField(duration, { duration = it }, label = { Text("Duration in minutes") }, isError = minutes == null || minutes !in 1..1440)
      OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, minLines = 2)
    }
  }, confirmButton = { TextButton({ onSave((initial ?: PlannerEntryEntity(title = "", date = day.toString())).copy(title = title, notes = notes, date = day.toString(), timeMinutes = time, durationMinutes = minutes!!)) }, enabled = valid) { Text("Save") } },
    dismissButton = { Row { if (initial != null && initial.id > 0) TextButton({ onDelete(initial.id) }) { Text("Delete", color = Rose) }; TextButton(onDismiss) { Text("Cancel") } } }, containerColor = Card)
}
