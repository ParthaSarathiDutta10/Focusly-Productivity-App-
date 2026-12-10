@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.focusly.app.feature.todo

import android.Manifest
import android.app.*
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import java.time.*
import java.time.format.DateTimeFormatter

@Composable
fun TaskEditor(
  initial: TaskEntity?,
  lists: List<TaskListEntity>,
  defaultList: Long,
  viewModel: TodoViewModel,
  onBack: () -> Unit,
) {
  val allChildren by viewModel.subtasks.collectAsState()
  var children by remember(initial?.id) { mutableStateOf<List<TaskSubtaskEntity>>(emptyList()) }
  var loadedChildren by remember(initial?.id) { mutableStateOf(false) }
  LaunchedEffect(allChildren,initial?.id) {
    if (!loadedChildren && (initial == null || allChildren.any { it.taskId == initial.id })) {
      children=allChildren.filter { it.taskId==initial?.id };loadedChildren=true
    }
  }
  var newChild by remember { mutableStateOf("") }
  var pinned by remember { mutableStateOf(initial?.isPinned?:false) }
  var title by remember { mutableStateOf(initial?.title ?: "") }
  var notes by remember { mutableStateOf(initial?.notes ?: "") }
  var notesOpen by remember { mutableStateOf(initial?.notes?.isNotBlank() == true) }
  var listId by remember { mutableLongStateOf(initial?.listId ?: defaultList) }
  var scheduledAt by remember { mutableStateOf(initial?.scheduledAt) }
  var alarm by remember { mutableStateOf(initial?.alarmEnabled ?: true) }
  var advance by remember { mutableIntStateOf(initial?.advanceMinutes ?: 0) }
  var full by remember { mutableStateOf(initial?.fullscreen ?: true) }
  var snooze by remember { mutableIntStateOf(initial?.snoozeMinutes ?: 5) }
  var tone by remember { mutableStateOf(initial?.toneUri ?: "") }
  var days by remember { mutableStateOf(TaskDates.parseDays(initial?.repeatDays ?: "")) }
  var picker by remember { mutableStateOf(false) }
  var listMenu by remember { mutableStateOf(false) }
  var numericDialog by remember { mutableStateOf<String?>(null) }
  var deleteConfirm by remember { mutableStateOf(false) }
  var warning by remember { mutableStateOf<String?>(null) }
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val notificationPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
  val voice =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let {
        title = it
      }
    }
  val ringtone =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      @Suppress("DEPRECATION")
      val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
      if (result.resultCode == Activity.RESULT_OK) tone = uri?.toString() ?: ""
    }
  val exactAllowed =
    Build.VERSION.SDK_INT < 31 ||
      context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
  fun openSchedule() {
    focusManager.clearFocus()
    picker = true
  }
  fun save() {
    if (title.isBlank()) {
      warning = "Enter a task title."
      return
    }
    if (scheduledAt != null && scheduledAt!! <= System.currentTimeMillis() && alarm) {
      warning = "Choose a future time, or turn off the alarm to save an overdue task."
      return
    }
    if (
      scheduledAt != null &&
        alarm &&
        TaskDates.alarmAt(scheduledAt!!, advance) <= System.currentTimeMillis()
    ) {
      warning = "This advance reminder is already in the past. Choose a shorter advance interval."
      return
    }
    viewModel.saveWithSubtasks(
      (initial ?: TaskEntity(title = "")).copy(
        isPinned = pinned,
        title = title,
        notes = notes,
        listId = listId,
        scheduledAt = scheduledAt,
        alarmEnabled = alarm,
        advanceMinutes = advance,
        fullscreen = full,
        snoozeMinutes = snooze,
        toneUri = tone,
        repeatDays = days.sorted().joinToString(","),
      ),
      children,
      onBack,
    )
  }
  Column(
    Modifier.fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp)
      .padding(bottom = 20.dp),
    verticalArrangement = Arrangement.spacedBy(15.dp),
  ) {
    Row(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back to tasks") }
      Text(if (initial == null) "New task" else "Edit task", fontWeight = FontWeight.SemiBold)
      IconButton({ save() }) { Icon(Icons.Outlined.Check, "Save task", tint = Purple) }
    }
    AppCard {
      OutlinedTextField(
        title,
        { title = it },
        Modifier.fillMaxWidth().testTag("task-title"),
        placeholder = { Text("What would you like to do?") },
        trailingIcon = {
          IconButton({
            runCatching {
                voice.launch(
                  Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(
                      RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                      RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                    )
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                )
              }
              .onFailure { warning = "Install a speech recognition app to use voice entry." }
          }) {
            Icon(Icons.Outlined.Mic, "Dictate task title", tint = Purple)
          }
        },
        shape = RoundedCornerShape(12.dp),
      )
      TextButton({ notesOpen = !notesOpen }) {
        Icon(if (notesOpen) Icons.Outlined.ExpandLess else Icons.Outlined.Add, null)
        Text(if (notesOpen) "Notes & context" else "Add notes")
      }
      if (notesOpen)
        OutlinedTextField(
          notes,
          { notes = it },
          Modifier.fillMaxWidth(),
          placeholder = { Text("Add notes…") },
          minLines = 3,
          shape = RoundedCornerShape(12.dp),
        )
    }
    AppCard(Modifier.fillMaxWidth()) {
      ToggleRow("Pin task", "Keep this active task above normal tasks",pinned,{pinned=it})
      SectionLabel("Subtasks")
      Text("${children.count { it.isCompleted }}/${children.size} completed • Parent completion stays independent",fontSize=11.sp,color=TextMuted)
      children.forEachIndexed { index,child ->
        Row(verticalAlignment=Alignment.CenterVertically) {
          Checkbox(child.isCompleted,{checked->children=children.toMutableList().also { it[index]=child.copy(isCompleted=checked) }})
          OutlinedTextField(child.title,{text->children=children.toMutableList().also { it[index]=child.copy(title=text) }},Modifier.weight(1f),singleLine=true)
          IconButton({ if(index>0) children=children.toMutableList().also { java.util.Collections.swap(it,index,index-1) } },enabled=index>0) { Icon(Icons.Outlined.ArrowUpward,"Move subtask up") }
          IconButton({ children=children.filterIndexed { i,_->i!=index } }) { Icon(Icons.Outlined.Close,"Delete subtask") }
        }
      }
      Row(verticalAlignment=Alignment.CenterVertically) {
        OutlinedTextField(newChild,{newChild=it},Modifier.weight(1f),placeholder={Text("New subtask")},singleLine=true)
        IconButton({ if(newChild.isNotBlank()) { children=children+TaskSubtaskEntity(taskId=initial?.id?:0,title=newChild.trim());newChild="";loadedChildren=true } }) { Icon(Icons.Outlined.Add,"Add subtask") }
      }
    }
    Text("ADD TO LIST", fontSize = 11.sp, color = TextMuted, letterSpacing = .6.sp)
    Box {
      AppCard(Modifier.fillMaxWidth().clickable { listMenu = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Outlined.Folder, null, tint = Blue)
          Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(lists.find { it.id == listId }?.name ?: "Default")
            Text("Personal workspace · Saved locally", fontSize = 10.sp, color = TextMuted)
          }
          Icon(Icons.Outlined.ExpandMore, "Choose task list")
        }
      }
      DropdownMenu(listMenu, { listMenu = false }) {
        lists.forEach { list ->
          DropdownMenuItem(
            { Text(list.name) },
            {
              listId = list.id
              listMenu = false
            },
          )
        }
      }
    }
    if (scheduledAt == null)
      PrimaryButton(
        "◷ Add date, time & alarm",
        {
          openSchedule()
          if (Build.VERSION.SDK_INT >= 33)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        color = Blue,
      )
    else {
      val time = Instant.ofEpochMilli(scheduledAt!!).atZone(ZoneId.systemDefault())
      AppCard {
        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("SCHEDULED TRIGGER", fontSize = 10.sp, color = Purple)
          IconButton({ scheduledAt = null }) {
            Icon(Icons.Outlined.Close, "Remove schedule", tint = Rose)
          }
        }
        Text(
          time.format(
            DateTimeFormatter.ofPattern(
              if (DateFormat.is24HourFormat(context)) "HH:mm" else "hh:mm a"
            )
          ),
          fontSize = 40.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.clickable { openSchedule() },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            time.format(DateTimeFormatter.ofPattern("EEE, d MMM · yyyy")),
            fontSize = 12.sp,
            color = Blue,
            modifier = Modifier.weight(1f),
          )
          IconButton({ openSchedule() }) {
            Icon(Icons.Outlined.EditCalendar, "Change date", tint = Blue)
          }
        }
        ToggleRow(
          "Task alarm",
          "Notify me at the scheduled time",
          alarm,
          {
            alarm = it
            if (it && Build.VERSION.SDK_INT >= 33)
              notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
          },
        )
      }
      if (alarm) {
        if (!exactAllowed)
          AppCard(color = Peach.copy(alpha = .10f)) {
            Text("Precise alarm access is off", color = Peach, fontWeight = FontWeight.Medium)
            Text(
              "Android may delay this alert. Enable exact alarms for precise timing.",
              fontSize = 12.sp,
              color = TextMuted,
            )
            TextButton({
              if (Build.VERSION.SDK_INT >= 31)
                context.startActivity(
                  Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:${context.packageName}"),
                  )
                )
            }) {
              Text("Allow exact alarms", color = Peach)
            }
          }
        AlarmWarnings()
        Text("ADVANCED ALARM MATRIX", fontSize = 11.sp, color = TextMuted, letterSpacing = .6.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          AlarmOption(
            "ADVANCE",
            if (advance == 0) "On time" else "$advance min before",
            "Choose when to ring",
            Modifier.weight(1f),
            { numericDialog = "Advance" },
          )
          AppCard(Modifier.weight(1f)) {
            Text("FULLSCREEN", fontSize = 10.sp, color = TextMuted)
            Text(if (full) "Enabled" else "Disabled", fontSize = 14.sp)
            Switch(full, { full = it })
            if (
              full &&
                Build.VERSION.SDK_INT >= 34 &&
                !context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
            )
              TextButton({
                context.startActivity(
                  Intent(
                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:${context.packageName}"),
                  )
                )
              }) {
                Text("Enable access", fontSize = 10.sp)
              }
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          AlarmOption(
            "SNOOZE",
            if (snooze == 0) "No snooze" else "$snooze min",
            "Tap to customize",
            Modifier.weight(1f),
            { numericDialog = "Snooze" },
          )
          AlarmOption(
            "TONE",
            if (tone.isEmpty()) "Default alarm" else "Custom tone",
            "System alarm picker",
            Modifier.weight(1f),
            {
              runCatching {
                  ringtone.launch(
                    Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                      .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                      .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                      .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                      .putExtra(
                        RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                        if (tone.isBlank()) null else Uri.parse(tone),
                      )
                  )
                }
                .onFailure { warning = "No system tone picker is available." }
            },
          )
        }
      }
      AppCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("REPEAT SCHEDULE", fontSize = 11.sp)
          Text(
            if (days.isEmpty()) "One time" else "${days.size} days/week",
            color = Blue,
            fontSize = 11.sp,
          )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
          listOf(7 to "S", 1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S").forEach {
            (day, label) ->
            Box(
              Modifier.size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (day in days) Blue else CardRaised)
                .clickable { days = if (day in days) days - day else days + day },
              contentAlignment = Alignment.Center,
            ) {
              Text(label, color = if (day in days) Bg else TextMuted, fontSize = 12.sp)
            }
          }
        }
      }
    }
    PrimaryButton(
      if (alarm && scheduledAt != null) "✓ Save Task with Alarm" else "✓ Save Task",
      { save() },
    )
    if (initial != null)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ viewModel.duplicate(initial, onBack) }) { Text("Duplicate", color = Blue) }
        TextButton({ deleteConfirm = true }) { Text("Delete task", color = Rose) }
      }
  }
  if (picker)
    SchedulePicker(scheduledAt, { picker = false }) {
      scheduledAt = it
      picker = false
    }
  numericDialog?.let { label ->
    MinuteChoiceDialog(
      label,
      if (label == "Advance") advance else snooze,
      { numericDialog = null },
    ) {
      if (label == "Advance") advance = it else snooze = it
      numericDialog = null
    }
  }
  if (deleteConfirm)
    AlertDialog(
      onDismissRequest = { deleteConfirm = false },
      title = { Text("Delete task?") },
      text = { Text("This removes the task and cancels its scheduled alarm.") },
      confirmButton = {
        TextButton({
          viewModel.delete(initial!!, onBack)
          deleteConfirm = false
        }) {
          Text("Delete", color = Rose)
        }
      },
      dismissButton = { TextButton({ deleteConfirm = false }) { Text("Cancel") } },
    )
  if (warning != null)
    AlertDialog(
      onDismissRequest = { warning = null },
      title = { Text("Review task") },
      text = { Text(warning!!) },
      confirmButton = { TextButton({ warning = null }) { Text("OK") } },
    )
}

@Composable
private fun AlarmOption(
  title: String,
  value: String,
  detail: String,
  modifier: Modifier,
  onClick: () -> Unit,
) {
  AppCard(modifier.clickable(onClick = onClick)) {
    Text(title, fontSize = 10.sp, color = TextMuted)
    Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    Text(detail, fontSize = 10.sp, color = TextMuted)
  }
}

@Composable
private fun MinuteChoiceDialog(
  title: String,
  current: Int,
  dismiss: () -> Unit,
  save: (Int) -> Unit,
) {
  var custom by remember { mutableStateOf(current.toString()) }
  AlertDialog(
    onDismissRequest = dismiss,
    title = { Text("$title interval") },
    text = {
      Column {
        listOf(0, 5, 10, 15, 30, 60).forEach { n ->
          TextButton({ save(n) }, Modifier.fillMaxWidth()) {
            Text(if (n == 0) if (title == "Advance") "On time" else "No snooze" else "$n minutes")
          }
        }
        OutlinedTextField(
          custom,
          { custom = it.filter(Char::isDigit).take(4) },
          label = { Text("Custom minutes") },
          singleLine = true,
        )
      }
    },
    confirmButton = {
      TextButton({ save(custom.toIntOrNull()?.coerceIn(0, 1440) ?: 0) }) { Text("Use custom") }
    },
    dismissButton = { TextButton(dismiss) { Text("Cancel") } },
  )
}
