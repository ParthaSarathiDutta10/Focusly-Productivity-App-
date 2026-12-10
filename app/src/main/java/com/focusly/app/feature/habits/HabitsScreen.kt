package com.focusly.app.feature.habits

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.database.HabitEntity
import com.focusly.app.core.designsystem.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun HabitsScreen(viewModel: HabitsViewModel = hiltViewModel(),startNew:Boolean=false,onNewConsumed:()->Unit={}) {
  LaunchedEffect(startNew) {if(startNew){viewModel.chooseType();onNewConsumed()}}
  val state by viewModel.state.collectAsStateWithLifecycle()
  BackHandler(state.local.screen != "LIST") { viewModel.back() }
  Box(Modifier.fillMaxSize()) {
    when (state.local.screen) {
      "TYPE" -> HabitTypeScreen(viewModel)
      "FORM" -> HabitFormScreen(state, viewModel)
      "DETAIL" ->
        state.activeHabit?.let { HabitDetailScreen(it, state, viewModel) }
          ?: HabitListScreen(state, viewModel)
      else -> HabitListScreen(state, viewModel)
    }
    state.local.logTarget?.let { target ->
      state.habits
        .find { it.id == target.habitId }
        ?.let { habit ->
          HabitEntryDialog(
            habit,
            target.date,
            state.entry(habit.id, target.date),
            state.local.error,
            viewModel,
          )
        }
    }
    HabitCelebration(state.local.celebration)
  }
}

@Composable
private fun HabitListScreen(state: HabitUiState, vm: HabitsViewModel) {
  val today = LocalDate.now()
  val date = state.local.selectedDate
  var filterMenu by remember { mutableStateOf(false) }
  var optionsMenu by remember { mutableStateOf(false) }
  val habits = state.visibleHabits
  LazyColumn(
    Modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item("header") {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(
          date.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
          color = TextPrimary,
          fontWeight = FontWeight.SemiBold,
          fontSize = 17.sp,
        )
        Text("Build your daily momentum", color = TextMuted, fontSize = 11.sp)
      }
      Box {
        CircleIcon(
          Icons.Outlined.FilterList,
          "Filter habits",
          { filterMenu = true },
          modifier = Modifier.size(38.dp),
        )
        DropdownMenu(filterMenu, { filterMenu = false }) {
          listOf(
              "ACTIVE" to "Active habits",
              "YES_NO" to "Yes or No",
              "MEASURABLE" to "Measurable",
              "ARCHIVED" to "Archived habits",
            )
            .forEach { (key, label) ->
              DropdownMenuItem(
                text = { Text(label) },
                onClick = {
                  vm.filter(key)
                  filterMenu = false
                },
              )
            }
        }
      }
      Spacer(Modifier.width(16.dp))
      CircleIcon(
        Icons.Outlined.Add,
        "Create habit",
        vm::chooseType,
        modifier = Modifier.size(38.dp),
      )
      Box {
        IconButton({ optionsMenu = true }) {
          Icon(Icons.Outlined.MoreVert, "Habit options", tint = TextMuted)
        }
        DropdownMenu(optionsMenu, { optionsMenu = false }) {
          DropdownMenuItem(
            text = {
              Text(if (state.celebrationEnabled) "Disable celebrations" else "Enable celebrations")
            },
            onClick = {
              vm.setCelebration(!state.celebrationEnabled)
              optionsMenu = false
            },
          )
          DropdownMenuItem(
            text = { Text("Return to today") },
            onClick = {
              vm.selectDate(today)
              optionsMenu = false
            },
          )
        }
      }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      IconButton({ vm.selectDate(date.minusDays(7)) }, Modifier.size(28.dp)) {
        Icon(Icons.Outlined.ChevronLeft, "Previous week", tint = TextMuted)
      }
      (6 downTo 0).forEach { offset ->
        val day = date.minusDays(offset.toLong())
        val selected = day == date
        Column(
          Modifier.weight(1f)
            .padding(horizontal = 2.dp)
            .background(
              if (selected) Brush.verticalGradient(listOf(Purple.copy(alpha = .8f), CardRaised))
              else Brush.verticalGradient(listOf(Card, Card)),
              RoundedCornerShape(13.dp),
            )
            .clickable { vm.selectDate(day) }
            .padding(vertical = 6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            if (day == today) "TODAY" else day.dayOfWeek.name.take(3),
            color = if (selected) TextPrimary else TextMuted,
            fontSize = 8.sp,
          )
          Text(
            day.dayOfMonth.toString(),
            color = TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            "•",
            color =
              if (habits.any { HabitCalculations.successful(it, state.entry(it.id, day)) }) Purple
              else TextMuted.copy(alpha = .4f),
            fontSize = 10.sp,
          )
        }
      }
      IconButton(
        { vm.selectDate(minOf(today, date.plusDays(7))) },
        Modifier.size(28.dp),
        enabled = date < today,
      ) {
        Icon(Icons.Outlined.ChevronRight, "Next week", tint = TextMuted)
      }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(
        if (date == today) "Today's Focus"
        else date.format(DateTimeFormatter.ofPattern("EEE, d MMM")),
        color = TextPrimary,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
      )
      Spacer(Modifier.width(6.dp))
      Text(
        "${habits.count{HabitCalculations.successful(it,state.entry(it.id,date))}} of ${habits.size} completed",
        color = TextMuted,
        fontSize = 10.sp,
        modifier = Modifier.weight(1f),
      )
      Text("LOCAL", color = Purple, fontSize = 9.sp, letterSpacing = .8.sp)
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
      Pill("All Categories",selected=state.local.categoryId==null,onClick={vm.category(null)})
      state.categories.forEach { cat->Pill(cat.name,selected=state.local.categoryId==cat.id,onClick={vm.category(cat.id)}) }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
      listOf("ALL" to "All Status","DONE" to "Completed","PENDING" to "Pending").forEach { (key,label)->Pill(label,selected=state.local.status==key,onClick={vm.status(key)}) }
      HabitCategoryManager(state,vm)
    }
    }
    if(habits.isEmpty()) item("empty") { EmptyState("No habits here","Create a habit or change your filters.","Create habit",vm::chooseType) }
    items(habits,key={it.id}) { HabitListCard(it,state,vm) }
    if(habits.isNotEmpty()) item("weekly") { WeeklyPerformance(state) }
    item("messages") {
      state.local.message?.let { Text(it,color=Purple,fontSize=12.sp) }
      state.local.error?.let { Text(it,color=Rose,fontSize=12.sp) }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun HabitListCard(habit: HabitEntity, state: HabitUiState, vm: HabitsViewModel) {
  val color = Color(habit.colorArgb)
  val date = state.local.selectedDate
  val entry = state.entry(habit.id, date)
  val overview = state.overviews.getValue(habit.id)
  var menu by remember { mutableStateOf(false) }
  HabitPanel(color = if (habit.type == "MEASURABLE") CardRaised else Card) {
    Row(
      Modifier.fillMaxWidth().testTag("habit-detail-${habit.id}").clickable { vm.detail(habit.id) },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        Modifier.size(34.dp).background(color.copy(alpha = .15f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          if (habit.type == "MEASURABLE") Icons.Outlined.BarChart else Icons.Outlined.CheckCircle,
          null,
          tint = color,
          modifier = Modifier.size(20.dp),
        )
      }
      Spacer(Modifier.width(9.dp))
      Column(Modifier.weight(1f)) {
        Text(
          habit.name,
          color = TextPrimary,
          fontWeight = FontWeight.SemiBold,
          fontSize = 15.sp,
          lineHeight = 18.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          habit.question.ifBlank { HabitCalculations.frequencyLabel(habit) },
          color = TextMuted,
          fontSize = 10.sp,
          lineHeight = 12.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (overview.currentStreak > 0) Pill("${overview.currentStreak}d 🔥", color = Peach)
      Box {
        IconButton({ menu = true }, Modifier.size(32.dp)) {
          Icon(Icons.Outlined.MoreVert, "Options for ${habit.name}", tint = TextMuted)
        }
        DropdownMenu(menu, { menu = false }) {
          DropdownMenuItem(
            text = { Text("View details") },
            onClick = {
              vm.detail(habit.id)
              menu = false
            },
          )
          DropdownMenuItem(
            text = { Text("Edit habit") },
            onClick = {
              vm.edit(habit)
              menu = false
            },
          )
          DropdownMenuItem(
            text = { Text(if (habit.archived) "Restore habit" else "Archive habit") },
            onClick = {
              vm.archive(habit)
              menu = false
            },
          )
        }
      }
    }
    Spacer(Modifier.height(4.dp))
    if (habit.type == "MEASURABLE") {
      val actual = entry?.numericValue ?: 0.0
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(
          formatHabitNumber(actual),
          color = TextPrimary,
          fontWeight = FontWeight.SemiBold,
          fontSize = 23.sp,
          lineHeight = 28.sp,
        )
        Text(
          " / ${formatHabitNumber(habit.targetValue)} ${habit.unit}",
          color = TextMuted,
          fontSize = 11.sp,
          modifier = Modifier.weight(1f),
        )
        Text(
          if (HabitCalculations.successful(habit, entry)) "Target met"
          else targetDescription(habit),
          color = color,
          fontSize = 10.sp,
        )
      }
      Spacer(Modifier.height(4.dp))
      LinearProgressIndicator(
        progress = {
          if (habit.targetValue > 0) (actual / habit.targetValue).toFloat().coerceIn(0f, 1f)
          else if (HabitCalculations.successful(habit, entry)) 1f else 0f
        },
        modifier = Modifier.fillMaxWidth().height(4.dp),
        color = color,
        trackColor = Bg,
      )
      Spacer(Modifier.height(6.dp))
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Quick log", color = TextMuted, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Pill("+ Log", color = color, selected = true, onClick = { vm.showLog(habit, date) })
      }
    } else {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
          "Consistency: ${overview.score.toInt()}%",
          color = TextMuted,
          fontSize = 10.sp,
          modifier = Modifier.weight(1f),
        )
        Pill(
          if (entry?.booleanValue == true) "✓ Done"
          else if (entry?.booleanValue == false) "× Failed" else "Tap to complete",
          color = color,
          selected = entry?.booleanValue == true,
          onClick = { vm.showLog(habit, date) },
        )
      }
    }
    Spacer(Modifier.height(4.dp))
    // Every row uses the same date order: seven aligned, directly editable past-day cells.
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      (6 downTo 0).forEach { offset ->
        val day = date.minusDays(offset.toLong())
        val logged = state.entry(habit.id, day)
        val success = HabitCalculations.successful(habit, logged)
        Column(
          Modifier.weight(1f)
            .background(
              if (success) color.copy(alpha = .22f) else Bg.copy(alpha = .5f),
              RoundedCornerShape(7.dp),
            )
            .clickable { vm.showLog(habit, day) }
            .padding(vertical = 2.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(day.dayOfWeek.name.take(1), color = TextMuted, fontSize = 8.sp, lineHeight = 10.sp)
          Text(
            if (habit.type == "MEASURABLE") logged?.numericValue?.let(::formatHabitNumber) ?: "—"
            else if (logged?.booleanValue == true) "✓"
            else if (logged?.booleanValue == false) "×" else "—",
            color = if (success) color else TextMuted,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
          )
        }
      }
    }
  }
}

internal fun targetDescription(habit: HabitEntity): String =
  when (habit.targetType) {
    "AT_MOST" -> "At most ${formatHabitNumber(habit.targetValue)}"
    "EXACTLY" -> "Exactly ${formatHabitNumber(habit.targetValue)}"
    else -> "Target ${formatHabitNumber(habit.targetValue)}"
  }

@Composable
internal fun HabitPanel(
  modifier: Modifier = Modifier,
  color: Color = Card,
  content: @Composable ColumnScope.() -> Unit,
) {
  AppCard(modifier.fillMaxWidth(), color) { Column(Modifier.fillMaxWidth(), content = content) }
}

@Composable
private fun WeeklyPerformance(state: HabitUiState) {
  val today = LocalDate.now()
  val active = state.habits.filter { !it.archived }
  val expected = active.sumOf { HabitCalculations.opportunities(it, today.minusDays(6), today) }
  val success =
    active.sumOf { habit ->
      state.entriesFor(habit.id).count {
        LocalDate.parse(it.localDate) in today.minusDays(6)..today &&
          HabitCalculations.successful(habit, it)
      }
    }
  val top =
    active.maxByOrNull { state.overviews[it.id]?.currentStreak ?: 0 }
  HabitPanel {
    SectionLabel("Weekly Performance")
    Text("Trailing 7 days momentum", color = TextMuted, fontSize = 10.sp)
    Spacer(Modifier.height(13.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Column(Modifier.weight(1f).background(Bg, RoundedCornerShape(12.dp)).padding(12.dp)) {
        Text("Success rate", color = TextMuted, fontSize = 10.sp)
        Text(
          "${if(expected==0.0) 0 else (success/expected*100).coerceAtMost(100.0).toInt()}%",
          color = TextPrimary,
          fontWeight = FontWeight.Bold,
          fontSize = 30.sp,
        )
        Text("$success successful logs", color = TextMuted, fontSize = 9.sp)
      }
      Column(Modifier.weight(1f).background(Bg, RoundedCornerShape(12.dp)).padding(12.dp)) {
        Text("Top streak", color = TextMuted, fontSize = 10.sp)
        Text(
          "${top?.let{state.overviews[it.id]?.currentStreak} ?: 0} days",
          color = Purple,
          fontWeight = FontWeight.Bold,
          fontSize = 27.sp,
        )
        Text(
          top?.name ?: "Your next beginning",
          color = TextMuted,
          fontSize = 9.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Spacer(Modifier.height(15.dp))
    Text("Completion curve", color = TextMuted, fontSize = 10.sp)
    val values =
      (6 downTo 0).map { n ->
        val date = today.minusDays(n.toLong())
        val due = active.count { HabitCalculations.eligible(it, date) }
        if (due == 0) 0.0
        else
          active.count { HabitCalculations.successful(it, state.entry(it.id, date)) }.toDouble() /
            due * 100
      }
    HabitLineChart(values, Purple, Modifier.fillMaxWidth().height(105.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      (6 downTo 0).forEach { n ->
        Text(today.minusDays(n.toLong()).dayOfWeek.name.take(3), color = TextMuted, fontSize = 9.sp)
      }
    }
  }
}

@Composable
private fun HabitTypeScreen(vm: HabitsViewModel) {
  Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    HabitInternalHeader("Choose Habit Type", "NEW HABIT SETUP", vm::back)
    Text(
      "Select how you want to measure and track your daily momentum",
      color = TextMuted,
      fontSize = 16.sp,
    )
    HabitTypeCard(
      "Yes or No",
      "Binary Completion",
      "Track whether you completed an activity each day. Perfect for daily routines and unbreakable streaks.",
      Purple,
      Icons.Outlined.CheckCircle,
      "Choose Yes or No",
    ) {
      vm.create("YES_NO")
    }
    HabitTypeCard(
      "Measurable",
      "Numeric & Time",
      "Track an amount, count, time duration or quantity with custom targets and units.",
      Blue,
      Icons.Outlined.BarChart,
      "Choose Measurable",
    ) {
      vm.create("MEASURABLE")
    }
    SectionLabel("Quick Starters")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Pill(
        "Cold shower",
        Purple,
        false,
        {
          vm.create("YES_NO")
          vm.updateDraft {
            it.copy(name = "Morning Cold Shower", question = "Did you take a cold shower today?")
          }
        },
      )
      Pill(
        "Reading 30m",
        Blue,
        false,
        {
          vm.create("MEASURABLE")
          vm.updateDraft {
            it.copy(
              name = "Daily Reading",
              question = "How many minutes did you read?",
              unit = "min",
              target = "30",
            )
          }
        },
      )
    }
    HabitPanel(color = Bg) {
      Text(
        "You can configure reminder schedules, advanced frequency and a personal question after choosing.",
        color = TextMuted,
        fontSize = 12.sp,
      )
    }
    Spacer(Modifier.height(16.dp))
  }
}

@Composable
private fun HabitTypeCard(
  title: String,
  badge: String,
  body: String,
  color: Color,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  button: String,
  onClick: () -> Unit,
) {
  HabitPanel {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier.size(56.dp).background(color.copy(alpha = .2f), RoundedCornerShape(17.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(30.dp))
      }
      Spacer(Modifier.width(13.dp))
      Column {
        Pill(badge, color)
        Text(title, color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
      }
    }
    Spacer(Modifier.height(16.dp))
    Text(body, color = TextMuted, fontSize = 14.sp, lineHeight = 21.sp)
    Spacer(Modifier.height(16.dp))
    if (title == "Yes or No")
      Row(
        Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(12.dp)).padding(12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
      ) {
        listOf("MON", "TUE", "WED", "THU", "TODAY").forEachIndexed { i, label ->
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = TextMuted, fontSize = 9.sp)
            Text(if (i == 3) "×" else "✓", color = color, fontSize = 19.sp)
          }
        }
      }
    else
      Column(Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(12.dp)).padding(14.dp)) {
        Text("e.g., Reading / Water intake", color = TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
          progress = { .72f },
          color = color,
          trackColor = CardRaised,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    Spacer(Modifier.height(16.dp))
    PrimaryButton(button, onClick, modifier = Modifier.fillMaxWidth(), color = color)
  }
}

@Composable
internal fun HabitInternalHeader(
  title: String,
  subtitle: String,
  onBack: () -> Unit,
  action: String? = null,
  onAction: (() -> Unit)? = null,
) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onBack, Modifier.size(34.dp)) {
      Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = TextMuted)
    }
    Column(Modifier.weight(1f).padding(start = 7.dp)) {
      Text(subtitle, color = Purple, fontSize = 10.sp, letterSpacing = .7.sp)
      Text(title, color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
    }
    if (action != null && onAction != null) Pill(action, Purple, true, onAction)
  }
}

@Composable
internal fun HabitLineChart(values: List<Double>, color: Color, modifier: Modifier = Modifier) {
  Canvas(modifier.padding(top = 12.dp, bottom = 8.dp)) {
    (0..4).forEach { index ->
      val y = size.height * index / 4
      drawLine(TextMuted.copy(alpha = .12f), Offset(0f, y), Offset(size.width, y), 1f)
    }
    if (values.isNotEmpty()) {
      val points =
        values.mapIndexed { i, v ->
          Offset(
            if (values.size == 1) size.width / 2 else size.width * i / (values.size - 1),
            size.height * (1 - (v / 100).toFloat().coerceIn(0f, 1f)),
          )
        }
      val path =
        Path().apply {
          moveTo(points.first().x, points.first().y)
          points.drop(1).forEach { lineTo(it.x, it.y) }
        }
      val fill =
        Path().apply {
          moveTo(points.first().x, size.height)
          points.forEach { lineTo(it.x, it.y) }
          lineTo(points.last().x, size.height)
          close()
        }
      drawPath(
        fill,
        Brush.verticalGradient(listOf(color.copy(alpha = .25f), color.copy(alpha = 0f))),
      )
      drawPath(path, color, style = Stroke(3.dp.toPx()))
      points
        .filterIndexed { i, _ -> i == 0 || i == points.lastIndex || i % 7 == 0 }
        .forEach { drawCircle(color, 3.dp.toPx(), it) }
    }
  }
}

@Composable
private fun HabitCelebration(trigger: Int) {
  val progress = remember { Animatable(1f) }
  LaunchedEffect(trigger) {
    if (trigger > 0) {
      progress.snapTo(0f)
      progress.animateTo(1f, tween(1300))
    }
  }
  if (progress.value < 1f)
    Canvas(Modifier.fillMaxSize()) {
      val random = Random(trigger)
      repeat(40) {
        val x = random.nextFloat() * size.width
        val drift = (random.nextFloat() - .5f) * size.width * .6f
        val speed = .5f + random.nextFloat() * .5f
        val y =
          (progress.value * speed * size.height * 1.2f) - random.nextFloat() * size.height * .25f
        val color = listOf(Purple, Peach, Blue, Rose)[it % 4].copy(alpha = 1 - progress.value)
        drawRect(
          color,
          Offset(x + drift * progress.value + sin(progress.value * 14 + it) * 8, y),
          Size(5.dp.toPx(), 9.dp.toPx()),
        )
      }
    }
}
