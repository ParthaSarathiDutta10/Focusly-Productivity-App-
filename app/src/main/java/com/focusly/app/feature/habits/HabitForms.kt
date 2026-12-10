package com.focusly.app.feature.habits

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusly.app.core.database.HabitEntity
import com.focusly.app.core.database.HabitEntryEntity
import com.focusly.app.core.designsystem.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HabitFormScreen(state: HabitUiState, vm: HabitsViewModel) {
  val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
  val context = LocalContext.current
  val draft = state.local.draft
  val numeric = draft.type == "MEASURABLE"
  var dialog by remember { mutableStateOf<String?>(null) }
  Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(15.dp),
  ) {
    HabitInternalHeader(
      if (draft.original == null) "New Habit" else "Edit Habit",
      if (numeric) "NUMERIC / TARGET" else "YES OR NO",
      vm::back,
      "Save",
      vm::save,
    )
    HabitFormGroup("Habit Identity") {
      HabitTextField(
        "Habit name",
        draft.name,
        { vm.updateDraft { d -> d.copy(name = it) } },
        "e.g., Daily Morning Cold Shower",
      )
      HabitTextField(
        "Daily question prompt",
        draft.question,
        { vm.updateDraft { d -> d.copy(question = it) } },
        "A small reflection for each day",
        singleLine = false,
      )
    }
    HabitFormGroup("Category") {
      Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Pill("Uncategorized",selected=draft.categoryId==null,onClick={vm.updateDraft { it.copy(categoryId=null) }})
        state.categories.forEach { cat -> Pill(cat.name,selected=draft.categoryId==cat.id,onClick={vm.updateDraft { it.copy(categoryId=cat.id) }}) }
      }
      HabitCategoryManager(state,vm)
    }
    if (numeric)
      HabitFormGroup("Measurement & Targets") {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
          listOf("min" to "Time / Minutes", "reps" to "Count / Reps", "ml" to "Volume / ml")
            .forEach { (unit, label) ->
              Pill(label, Blue, draft.unit == unit, { vm.updateDraft { it.copy(unit = unit) } })
            }
        }
        HabitTextField(
          "Unit",
          draft.unit,
          { vm.updateDraft { d -> d.copy(unit = it) } },
          "minutes, pages, miles or a custom unit",
        )
        HabitTextField(
          "Daily target",
          draft.target,
          { vm.updateDraft { d -> d.copy(target = it) } },
          "45",
          numeric = true,
        )
        Text("Target rule", color = TextMuted, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("AT_LEAST" to "At least", "AT_MOST" to "At most", "EXACTLY" to "Exactly")
            .forEach { (key, label) ->
              Pill(
                label,
                Blue,
                draft.targetType == key,
                { vm.updateDraft { it.copy(targetType = key) } },
              )
            }
        }
        Text(
          when (draft.targetType) {
            "AT_MOST" -> "A recorded amount succeeds when it is at or below your target."
            "EXACTLY" -> "A recorded amount succeeds when it equals your target."
            else -> "A recorded amount succeeds when it reaches or exceeds your target."
          },
          color = TextMuted,
          fontSize = 11.sp,
          lineHeight = 16.sp,
        )
      }
    HabitFormGroup("Visual Presence") {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
          Modifier.size(48.dp)
            .background(Color(draft.color).copy(alpha = .18f), RoundedCornerShape(14.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            if (numeric) Icons.Outlined.MenuBook else Icons.Outlined.AcUnit,
            null,
            tint = Color(draft.color),
          )
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
          Text(
            if (numeric) "Progress Aura" else "Habit Emblem",
            color = TextPrimary,
            fontSize = 14.sp,
          )
          Text("Your color follows every log and chart", color = TextMuted, fontSize = 10.sp)
        }
        Pill("Change", Color(draft.color), false, { dialog = "COLOR" })
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        habitPalette.take(8).forEach { color ->
          Box(
            Modifier.size(29.dp)
              .background(Color(color), CircleShape)
              .then(
                if (draft.color == color) Modifier.border(2.dp, TextPrimary, CircleShape)
                else Modifier
              )
              .clickable { vm.updateDraft { it.copy(color = color) } },
            contentAlignment = Alignment.Center,
          ) {
            if (draft.color == color)
              Icon(Icons.Outlined.Check, null, tint = Bg, modifier = Modifier.size(17.dp))
          }
        }
      }
    }
    HabitFormGroup("Cadence & Schedule") {
      val preview = runCatching { draft.entity() }.getOrNull()
      HabitSettingRow(
        "Frequency",
        preview?.let(HabitCalculations::frequencyLabel) ?: "Every day",
        Icons.Outlined.CalendarMonth,
      ) {
        dialog = "FREQUENCY"
      }
      Text("Target days", color = TextMuted, fontSize = 11.sp)
      WeekdaySelector(
        draft.weekdays,
        { days -> vm.updateDraft { it.copy(weekdays = days, frequencyType = "WEEKDAYS") } },
        Color(draft.color),
      )
      Text(
        if (draft.frequencyType == "WEEKDAYS")
          "Only selected weekdays count toward your score and streak."
        else
          "Choose weekdays to use a specific-day schedule, or change Frequency for flexible goals.",
        color = TextMuted,
        fontSize = 10.sp,
        lineHeight = 15.sp,
      )
    }
    HabitFormGroup("Reminders & Alarm") {
      ToggleRow(
        "Daily habit reminder",
        "A local notification at your chosen time",
        draft.reminderMinutes != null,
        { enabled ->
          vm.updateDraft { it.copy(reminderMinutes = if (enabled) 8 * 60 else null) }
          if (enabled && Build.VERSION.SDK_INT >= 33)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
      )
      if (draft.reminderMinutes != null) {
        HabitSettingRow("Scheduled time", habitTime(draft.reminderMinutes), Icons.Outlined.Alarm) {
          dialog = "TIME"
        }
        HabitSettingRow(
          "Reminder days",
          if (draft.reminderDays.size == 7) "Any day of the week"
          else draft.reminderDays.sorted().joinToString(", ") { DayOfWeek.of(it).name.take(3) },
          Icons.Outlined.DateRange,
        ) {
          dialog = "DAYS"
        }
      }
    }
    HabitFormGroup("Personal Notes") {
      HabitTextField(
        "Notes (optional)",
        draft.notes,
        { vm.updateDraft { d -> d.copy(notes = it) } },
        "Add context, a cue or a reason to keep going",
        singleLine = false,
      )
    }
    state.local.error?.let { Text(it, color = Rose, fontSize = 12.sp) }
    PrimaryButton(
      if (state.local.busy) "Saving…"
      else if (draft.original == null) "Create Habit & Start Day 1" else "Save Habit Changes",
      vm::save,
      modifier = Modifier.fillMaxWidth(),
      color = Color(draft.color),
      enabled = !state.local.busy,
    )
    Text(
      "Every entry is stored on this device. You can edit targets and schedules without erasing your history.",
      color = TextMuted,
      fontSize = 10.sp,
      lineHeight = 15.sp,
    )
    Spacer(Modifier.height(16.dp))
  }
  when (dialog) {
    "COLOR" ->
      HabitColorDialog(
        draft.color,
        {
          vm.updateDraft { d -> d.copy(color = it) }
          dialog = null
        },
        { dialog = null },
      )
    "FREQUENCY" ->
      HabitFrequencyDialog(
        draft,
        { frequency, count, interval, days ->
          vm.updateDraft {
            it.copy(frequencyType = frequency, count = count, interval = interval, weekdays = days)
          }
          dialog = null
        },
        { dialog = null },
      )
    "DAYS" ->
      HabitReminderDaysDialog(
        draft.reminderDays,
        { days ->
          vm.updateDraft { it.copy(reminderDays = days) }
          dialog = null
        },
        { dialog = null },
      )
    "TIME" -> {
      val time =
        rememberTimePickerState(
          initialHour = (draft.reminderMinutes ?: 480) / 60,
          initialMinute = (draft.reminderMinutes ?: 480) % 60,
          is24Hour = android.text.format.DateFormat.is24HourFormat(context),
        )
      AlertDialog(
        onDismissRequest = { dialog = null },
        title = { Text("Reminder Time") },
        text = { TimePicker(time) },
        confirmButton = {
          TextButton({
            vm.updateDraft { it.copy(reminderMinutes = time.hour * 60 + time.minute) }
            dialog = null
          }) {
            Text("Done")
          }
        },
        dismissButton = {
          Row {
            TextButton({
              vm.updateDraft { it.copy(reminderMinutes = null) }
              dialog = null
            }) {
              Text("Clear")
            }
            TextButton({ dialog = null }) { Text("Cancel") }
          }
        },
        containerColor = Card,
      )
    }
  }
}

internal val habitPalette =
  listOf(
    0xFFAA7BFF,
    0xFF54DDED,
    0xFFFFD477,
    0xFFED5BAA,
    0xFF6FDC9C,
    0xFF6A6BFF,
    0xFFFF7283,
    0xFFB3B6C3,
    0xFFEF9DA5,
    0xFFFFAF94,
    0xFFFFCF7B,
    0xFFFFEEA5,
    0xFF60E6A1,
    0xFFC1DE96,
    0xFFDCE895,
    0xFFFFFF9B,
    0xFF81C9C3,
    0xFF7CDBE2,
    0xFF8ACCF1,
    0xFF9FC4FF,
  )

internal fun habitTime(minutes: Int): String {
  val hour = minutes / 60
  return "${if(hour%12==0) 12 else hour%12}:${(minutes%60).toString().padStart(2,'0')} ${if(hour<12) "AM" else "PM"}"
}

@Composable
private fun HabitFormGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
  HabitPanel {
    Text(title.uppercase(), color = TextMuted, fontSize = 10.sp, letterSpacing = .5.sp)
    Spacer(Modifier.height(12.dp))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
  }
}

@Composable
internal fun HabitTextField(
  label: String,
  value: String,
  onValue: (String) -> Unit,
  placeholder: String = "",
  singleLine: Boolean = true,
  numeric: Boolean = false,
) {
  OutlinedTextField(
    value,
    onValue,
    modifier = Modifier.fillMaxWidth().testTag(label),
    label = { Text(label, fontSize = 11.sp) },
    placeholder = { Text(placeholder, fontSize = 12.sp) },
    singleLine = singleLine,
    minLines = if (singleLine) 1 else 2,
    shape = RoundedCornerShape(12.dp),
    keyboardOptions =
      KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text),
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Purple,
        unfocusedBorderColor = TextMuted.copy(alpha = .18f),
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedContainerColor = Bg.copy(alpha = .35f),
        unfocusedContainerColor = Bg.copy(alpha = .35f),
      ),
  )
}

@Composable
private fun HabitSettingRow(
  title: String,
  value: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
) {
  Row(
    Modifier.fillMaxWidth()
      .background(Bg.copy(alpha = .3f), RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, null, tint = Purple, modifier = Modifier.size(20.dp))
    Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
      Text(title, color = TextPrimary, fontSize = 12.sp)
      Text(value, color = TextMuted, fontSize = 11.sp)
    }
    Icon(Icons.Outlined.ChevronRight, null, tint = TextMuted, modifier = Modifier.size(18.dp))
  }
}

@Composable
internal fun WeekdaySelector(days: Set<Int>, onChange: (Set<Int>) -> Unit, color: Color = Purple) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    (1..7).forEach { day ->
      Box(
        Modifier.weight(1f)
          .aspectRatio(1f)
          .background(if (day in days) color else Bg, CircleShape)
          .clickable { onChange(if (day in days) days - day else days + day) },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          DayOfWeek.of(day).name.take(1),
          color = if (day in days) Bg else TextMuted,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun HabitColorDialog(selected: Long, onSelect: (Long) -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Change color") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        habitPalette.chunked(4).forEach { row ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            row.forEach { color ->
              Box(
                Modifier.size(43.dp)
                  .background(Color(color), CircleShape)
                  .then(
                    if (selected == color) Modifier.border(3.dp, TextPrimary, CircleShape)
                    else Modifier
                  )
                  .clickable { onSelect(color) },
                contentAlignment = Alignment.Center,
              ) {
                if (selected == color) Icon(Icons.Outlined.Check, "Selected color", tint = Bg)
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
    containerColor = Card,
  )
}

@Composable
private fun HabitFrequencyDialog(
  draft: HabitDraft,
  onSave: (String, String, String, Set<Int>) -> Unit,
  onDismiss: () -> Unit,
) {
  var type by remember { mutableStateOf(draft.frequencyType) }
  var count by remember { mutableStateOf(draft.count) }
  var interval by remember { mutableStateOf(draft.interval) }
  var days by remember { mutableStateOf(draft.weekdays) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Habit frequency") },
    text = {
      Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        listOf(
            "DAILY" to "Every day",
            "EVERY_N_DAYS" to "Every N days",
            "WEEKLY_COUNT" to "N times per week",
            "MONTHLY_COUNT" to "N times per month",
            "COUNT_IN_N_DAYS" to "N times in N days",
            "WEEKDAYS" to "Specific weekdays",
          )
          .forEach { (key, label) ->
            Row(
              Modifier.fillMaxWidth().clickable { type = key },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(type == key, { type = key })
              Text(label, color = TextPrimary, fontSize = 13.sp)
            }
          }
        if (type in setOf("WEEKLY_COUNT", "MONTHLY_COUNT", "COUNT_IN_N_DAYS"))
          HabitTextField("Occurrences", count, { count = it }, numeric = true)
        if (type in setOf("EVERY_N_DAYS", "COUNT_IN_N_DAYS"))
          HabitTextField("Number of days", interval, { interval = it }, numeric = true)
        if (type == "WEEKDAYS") WeekdaySelector(days, { days = it })
        if (type in setOf("WEEKLY_COUNT", "MONTHLY_COUNT", "COUNT_IN_N_DAYS"))
          Text(
            "Complete your quota within each period. You can log on any day; an unfinished period breaks the streak when it ends.",
            color = TextMuted,
            fontSize = 11.sp,
          )
      }
    },
    confirmButton = { TextButton({ onSave(type, count, interval, days) }) { Text("Save") } },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    containerColor = Card,
  )
}

@Composable
private fun HabitReminderDaysDialog(
  initial: Set<Int>,
  onSave: (Set<Int>) -> Unit,
  onDismiss: () -> Unit,
) {
  var days by remember { mutableStateOf(initial) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Select days") },
    text = {
      Column {
        listOf(6, 7, 1, 2, 3, 4, 5).forEach { day ->
          Row(
            Modifier.fillMaxWidth().clickable {
              days = if (day in days) days - day else days + day
            },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(day in days, { checked -> days = if (checked) days + day else days - day })
            Text(
              DayOfWeek.of(day).name.lowercase().replaceFirstChar(Char::uppercase),
              color = TextPrimary,
            )
          }
        }
      }
    },
    confirmButton = { TextButton({ onSave(days) }) { Text("OK") } },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    containerColor = Card,
  )
}

@Composable
internal fun HabitEntryDialog(
  habit: HabitEntity,
  date: LocalDate,
  entry: HabitEntryEntity?,
  error: String?,
  vm: HabitsViewModel,
) {
  var number by
    remember(habit.id, date) { mutableStateOf(entry?.numericValue?.let(::formatHabitNumber) ?: "") }
  var note by remember(habit.id, date) { mutableStateOf(entry?.note ?: "") }
  AlertDialog(
    onDismissRequest = vm::closeLog,
    title = {
      Column {
        Text(habit.name, color = TextPrimary, fontSize = 20.sp)
        Text(
          date.format(DateTimeFormatter.ofPattern("EEEE, d MMM yyyy")),
          color = TextMuted,
          fontSize = 12.sp,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
        if (habit.question.isNotBlank())
          Text(habit.question, color = Color(habit.colorArgb), fontSize = 14.sp)
        if (habit.type == "MEASURABLE") {
          HabitTextField("Value (${habit.unit})", number, { number = it }, "0", numeric = true)
          Text("${targetDescription(habit)} ${habit.unit}", color = TextMuted, fontSize = 11.sp)
        }
        HabitTextField(
          "Entry notes (optional)",
          note,
          { note = it },
          "What helped, or what got in the way?",
          singleLine = false,
        )
        if (habit.type == "YES_NO")
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
              { vm.saveLog(boolean = true, note = note) },
              modifier = Modifier.weight(1f),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = Color(habit.colorArgb),
                  contentColor = Bg,
                ),
            ) {
              Icon(Icons.Outlined.Check, null, Modifier.size(18.dp))
              Text("Success", fontSize = 12.sp)
            }
            OutlinedButton(
              { vm.saveLog(boolean = false, note = note) },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Outlined.Close, null, Modifier.size(18.dp))
              Text("Fail", fontSize = 12.sp)
            }
          }
        error?.let { Text(it, color = Rose, fontSize = 12.sp) }
      }
    },
    confirmButton = {
      if (habit.type == "MEASURABLE")
        TextButton({ vm.saveLog(numeric = number, note = note) }) {
          Text("Save", color = Color(habit.colorArgb))
        }
      else TextButton(vm::closeLog) { Text("Cancel") }
    },
    dismissButton = {
      Row {
        if (entry != null) TextButton(vm::clearLog) { Text("Clear entry", color = Rose) }
        if (habit.type == "MEASURABLE") TextButton(vm::closeLog) { Text("Cancel") }
      }
    },
    containerColor = Card,
  )
}
