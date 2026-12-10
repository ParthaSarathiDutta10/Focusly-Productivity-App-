package com.focusly.app.feature.goals

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.focusly.app.feature.finance.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun GoalsScreen(onBack: () -> Unit, vm: GoalsViewModel = hiltViewModel()) {
  val allGoals by vm.allGoals.collectAsStateWithLifecycle()
  val goals by vm.goals.collectAsStateWithLifecycle()
  val overview by vm.overview.collectAsStateWithLifecycle()
  val selectedId by vm.selectedId.collectAsStateWithLifecycle()
  val selectedGoal by vm.selectedGoal.collectAsStateWithLifecycle()
  val milestones by vm.milestones.collectAsStateWithLifecycle()
  val children by vm.children.collectAsStateWithLifecycle()
  val history by vm.history.collectAsStateWithLifecycle()
  val goalLimit by vm.loadedGoalLimit.collectAsStateWithLifecycle()
  val historyLimit by vm.loadedHistoryLimit.collectAsStateWithLifecycle()
  val chart by vm.historyChart.collectAsStateWithLifecycle()
  val query by vm.query.collectAsStateWithLifecycle()
  val completedFilter by vm.completedFilter.collectAsStateWithLifecycle()
  val busy by vm.busy.collectAsStateWithLifecycle()
  val error by vm.error.collectAsStateWithLifecycle()
  val exported by vm.exportResult.collectAsStateWithLifecycle()
  var menu by remember { mutableStateOf(false) }
  var editor by remember { mutableStateOf<GoalEntity?>(null) }
  var milestoneEditor by remember { mutableStateOf<GoalMilestoneEntity?>(null) }
  var progressEditor by remember { mutableStateOf<GoalEntity?>(null) }
  var deleteGoal by remember { mutableStateOf<GoalEntity?>(null) }
  var deleteMilestone by remember { mutableStateOf<Long?>(null) }
  var deleteHistory by remember { mutableStateOf<Long?>(null) }
  val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let(vm::exportCsv) }
  val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let(vm::exportPdf) }
  fun newGoal(parent: Long? = null) { editor = GoalEntity(name = "", startDate = LocalDate.now().toString(), parentGoalId = parent) }
  BackHandler(selectedId != null) { vm.open(null) }

  Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton({ if (selectedId != null) vm.open(null) else onBack() }) { Icon(Icons.Outlined.ArrowBack, "Back") }
      Column(Modifier.weight(1f)) { Text(if (selectedId == null) "Goals & Milestones" else "Goal Detail", fontWeight = FontWeight.SemiBold, fontSize = 20.sp); Text("Small steps. Lasting progress.", color = TextMuted, fontSize = 11.sp) }
      IconButton({ newGoal() }) { Icon(Icons.Outlined.Add, "Create goal", tint = Purple) }
      Box {
        IconButton({ menu = true }) { Icon(Icons.Outlined.MoreVert, "Goal actions") }
        DropdownMenu(menu, { menu = false }) {
          DropdownMenuItem(text = { Text("Export all goals CSV") }, onClick = { menu = false; csv.launch("Focusly-goals.csv") })
          DropdownMenuItem(text = { Text("Export goal PDF report") }, onClick = { menu = false; pdf.launch("Focusly-goals.pdf") })
        }
      }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Purple)
    if (error != null) Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(error ?: "", Modifier.weight(1f), color = Rose, fontSize = 12.sp)
      IconButton({ vm.error.value = null }) { Icon(Icons.Outlined.Close, "Dismiss error", modifier = Modifier.size(16.dp)) }
    }
    if (selectedId == null) {
      LazyColumn(Modifier.fillMaxSize().testTag("goals-list"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
          Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(Purple.copy(alpha = .18f), Card))).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("YOUR PROGRESS PULSE", fontSize = 10.sp, color = TextMuted, letterSpacing = .7.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              GoalMetric("Active goals", overview.first.toString(), Purple)
              GoalMetric("Completed", overview.second.toString(), FinanceGreen)
              GoalMetric("Avg. progress", "${(overview.third * 100).toInt()}%", Peach)
            }
            FinanceProgress(overview.third, Purple)
            Text("From your recorded values and milestones", color = TextMuted, fontSize = 10.sp)
          }
        }
        item {
          OutlinedTextField(query, vm::setQuery, Modifier.fillMaxWidth(), placeholder = { Text("Search goals or categories", fontSize = 12.sp) }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp))
          Spacer(Modifier.height(10.dp))
          FinanceChoices(listOf("all" to "All goals", "active" to "Active", "done" to "Completed"), when (completedFilter) { true -> "done"; false -> "active"; null -> "all" }, { vm.setCompletedFilter(when (it) { "active" -> false; "done" -> true; else -> null }) })
        }
        if (goals.isEmpty()) item { EmptyState("A goal begins with one step", "Choose a clear target, add milestones, and record your progress.", "Create your first goal") { newGoal() } }
        items(goals, key = { it.id }) { goal -> GoalCard(goal) { vm.open(goal.id) } }
        if (goals.size >= goalLimit) item { TextButton(vm::loadMoreGoals, Modifier.fillMaxWidth()) { Text("Load more goals") } }
        item { PrimaryButton("＋ Create New Goal", { newGoal() }) }
      }
    } else {
      val goal = selectedGoal?.takeIf { it.id == selectedId }
      if (goal == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Purple) }
      else GoalDetail(goal, milestones, children, history, chart, busy, historyLimit,
        onEdit = { editor = goal }, onDelete = { deleteGoal = goal }, onProgress = { progressEditor = goal },
        onAddMilestone = { milestoneEditor = GoalMilestoneEntity(goalId = goal.id, title = "") },
        onEditMilestone = { milestoneEditor = it }, onCompleteMilestone = vm::completeMilestone,
        onDeleteMilestone = { deleteMilestone = it }, onReorder = { vm.moveMilestone(goal.id, it) },
        onChild = vm::open, onAddChild = { newGoal(goal.id) }, onDeleteHistory = { deleteHistory = it }, onMoreHistory = vm::loadMoreHistory)
    }
  }
  editor?.let { GoalEditor(it, allGoals, vm) { editor = null } }
  milestoneEditor?.let { MilestoneEditor(it, vm) { milestoneEditor = null } }
  progressEditor?.let { GoalProgressEditor(it, vm) { progressEditor = null } }
  deleteGoal?.let { goal -> FinanceDeleteDialog("Delete ${goal.name}?", "This removes its milestones and progress history. Sub-goals become standalone goals.", { deleteGoal = null }, { vm.deleteGoal(goal.id) { deleteGoal = null } }) }
  deleteMilestone?.let { id -> FinanceDeleteDialog("Delete milestone?", "Milestone goals recalculate their progress after deletion.", { deleteMilestone = null }, { vm.deleteMilestone(id); deleteMilestone = null }) }
  deleteHistory?.let { id -> FinanceDeleteDialog("Delete history point?", "This removes a history record. Your current goal value stays as recorded.", { deleteHistory = null }, { vm.deleteHistory(id); deleteHistory = null }) }
  exported?.let { FinanceExportDialog(it, { vm.exportResult.value = null }, { vm.error.value = it }) }
}

private fun goalIcon(type: String): ImageVector = when (type) {
  "MONEY" -> Icons.Outlined.Savings
  "COUNT" -> Icons.Outlined.Flag
  "MILESTONE" -> Icons.Outlined.Route
  "NUMERIC" -> Icons.Outlined.TrendingUp
  else -> Icons.Outlined.TrackChanges
}

private fun goalValue(value: String, type: String): String = if (type == "MONEY") FinanceMath.formatMoney(FinanceMath.parseMinor(value)) else value + if (type == "PERCENTAGE") "%" else ""

@Composable
private fun GoalMetric(label: String, value: String, color: Color) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(value, color = color, fontSize = 25.sp, fontWeight = FontWeight.SemiBold); Text(label, color = TextMuted, fontSize = 10.sp) }
}

@Composable
private fun GoalCard(goal: GoalEntity, onOpen: () -> Unit) {
  val progress = remember(goal) { GoalMath.progress(goal) }
  val accent = Color(goal.color)
  AppCard(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(38.dp).clip(CircleShape).background(accent.copy(alpha = .15f)), contentAlignment = Alignment.Center) { Icon(goalIcon(goal.goalType), null, tint = accent) }
      Column(Modifier.weight(1f).padding(start = 10.dp)) { Text(goal.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold); Text("${goal.category} · ${goal.goalType.lowercase()}", color = TextMuted, fontSize = 10.sp) }
      Icon(if (goal.isCompleted) Icons.Outlined.CheckCircle else Icons.Outlined.ChevronRight, "Open goal", tint = accent)
    }
    if (goal.description.isNotBlank()) Text(goal.description, color = TextMuted, fontSize = 12.sp, maxLines = 2)
    FinanceProgress(progress.fraction, accent)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text("${goalValue(goal.currentValue, goal.goalType)} / ${goalValue(goal.targetValue, goal.goalType)}", fontSize = 12.sp)
      Text("${(progress.fraction * 100).toInt()}%", color = accent, fontSize = 12.sp)
    }
    Text(goal.deadline?.let { "Deadline · $it" } ?: "No deadline", color = TextMuted, fontSize = 10.sp)
  }
}

@Composable
private fun GoalDetail(goal: GoalEntity, milestones: List<GoalMilestoneEntity>, children: List<GoalEntity>, history: List<GoalProgressEntryEntity>, chart: List<Float>, busy: Boolean, historyLimit: Int,
  onEdit: () -> Unit, onDelete: () -> Unit, onProgress: () -> Unit, onAddMilestone: () -> Unit,
  onEditMilestone: (GoalMilestoneEntity) -> Unit, onCompleteMilestone: (Long, Boolean) -> Unit, onDeleteMilestone: (Long) -> Unit, onReorder: (List<Long>) -> Unit,
  onChild: (Long) -> Unit, onAddChild: () -> Unit, onDeleteHistory: (Long) -> Unit, onMoreHistory: () -> Unit) {
  val accent = Color(goal.color)
  val progress = remember(goal, milestones) { GoalMath.progress(goal, milestones) }
  LazyColumn(Modifier.fillMaxSize().testTag("goal-detail"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    item {
      AppCard(Modifier.fillMaxWidth(), accent.copy(alpha = .12f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(goalIcon(goal.goalType), null, tint = accent)
          Text("${goal.category} · ${goal.goalType.lowercase()}", Modifier.weight(1f).padding(start = 8.dp), color = TextMuted, fontSize = 11.sp)
          IconButton(onEdit) { Icon(Icons.Outlined.Edit, "Edit goal", tint = TextMuted) }
        }
        Text(goal.name, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
        Text("Started ${goal.startDate}${goal.deadline?.let { " · Due $it" } ?: ""}", color = TextMuted, fontSize = 11.sp)
        if (goal.description.isNotBlank()) Text(goal.description, color = TextMuted, fontSize = 13.sp)
        Text(goalValue(progress.current.toPlainString(), goal.goalType), color = accent, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
        Text("Target: ${goalValue(progress.target.toPlainString(), goal.goalType)}", color = TextMuted, fontSize = 12.sp)
        FinanceProgress(progress.fraction, accent)
        Text(if (progress.isComplete) "Goal completed" else "${(progress.fraction * 100).toInt()}% of your target", color = accent, fontSize = 12.sp)
        if (goal.notes.isNotBlank()) Text(goal.notes, color = TextMuted, fontSize = 12.sp)
        if (goal.goalType != "MILESTONE") PrimaryButton("＋ Record Progress", onProgress, color = accent, enabled = !busy)
      }
    }
    item { SectionLabel("Milestone Roadmap", "Add") { onAddMilestone() } }
    if (milestones.isEmpty()) item { Text("Break this goal into manageable steps.", color = TextMuted, fontSize = 12.sp) }
    itemsIndexed(milestones, key = { _, value -> "milestone-${value.id}" }) { index, milestone ->
      AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(milestone.isCompleted, { onCompleteMilestone(milestone.id, it) }, enabled = !busy, colors = CheckboxDefaults.colors(checkedColor = accent))
          Column(Modifier.weight(1f).clickable { onEditMilestone(milestone) }) {
            Text(milestone.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (milestone.description.isNotBlank()) Text(milestone.description, color = TextMuted, fontSize = 11.sp)
            milestone.dueDate?.let { Text("Due $it", color = TextMuted, fontSize = 10.sp) }
          }
          IconButton({ onDeleteMilestone(milestone.id) }, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "Delete milestone", tint = TextMuted, modifier = Modifier.size(19.dp)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
          Text(if (milestone.isCompleted) "Completed" else "Pending", color = if (milestone.isCompleted) accent else TextMuted, fontSize = 10.sp, modifier = Modifier.weight(1f))
          IconButton({ val ids = milestones.map { it.id }.toMutableList(); val previous = ids[index - 1]; ids[index - 1] = ids[index]; ids[index] = previous; onReorder(ids) }, enabled = !busy && index > 0, modifier = Modifier.size(34.dp)) { Icon(Icons.Outlined.ArrowUpward, "Move milestone up", modifier = Modifier.size(17.dp)) }
          IconButton({ val ids = milestones.map { it.id }.toMutableList(); val next = ids[index + 1]; ids[index + 1] = ids[index]; ids[index] = next; onReorder(ids) }, enabled = !busy && index < milestones.lastIndex, modifier = Modifier.size(34.dp)) { Icon(Icons.Outlined.ArrowDownward, "Move milestone down", modifier = Modifier.size(17.dp)) }
        }
      }
    }
    item { SectionLabel("Sub-goals", "Add") { onAddChild() } }
    if (children.isEmpty()) item { Text("Connect smaller goals to this target.", color = TextMuted, fontSize = 12.sp) }
    items(children, key = { "child-${it.id}" }) { child -> GoalCard(child) { onChild(child.id) } }
    item {
      AppCard(Modifier.fillMaxWidth()) {
        SectionLabel("Progress History")
        if (chart.isEmpty()) Text("Record progress to see your trend.", color = TextMuted, fontSize = 12.sp)
        else {
          FinanceLineChart(chart, accent)
          Text("Absolute values scaled to the current target · Latest ${chart.size} records", color = TextMuted, fontSize = 10.sp)
        }
      }
    }
    items(history, key = { "history-${it.id}" }) { entry ->
      Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Card).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.TrendingUp, null, tint = accent, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(start = 9.dp)) {
          Text(entry.note.ifBlank { "Progress recorded" }, fontSize = 13.sp)
          Text(Instant.ofEpochMilli(entry.recordedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d · HH:mm")), color = TextMuted, fontSize = 10.sp)
        }
        Text(entry.value, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        IconButton({ onDeleteHistory(entry.id) }, Modifier.size(34.dp), enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "Delete history point", tint = TextMuted, modifier = Modifier.size(17.dp)) }
      }
    }
    if (history.size >= historyLimit) item { TextButton(onMoreHistory, Modifier.fillMaxWidth()) { Text("Load older progress") } }
    item { TextButton(onDelete, Modifier.fillMaxWidth()) { Text("Delete this goal", color = Rose) } }
  }
}
