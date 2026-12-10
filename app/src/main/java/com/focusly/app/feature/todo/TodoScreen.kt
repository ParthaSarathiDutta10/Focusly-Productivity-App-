@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.focusly.app.feature.todo

import android.app.NotificationManager
import android.content.*
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
fun TodoScreen(
  startNew: Boolean = false,
  onNewConsumed: () -> Unit = {},
  viewModel: TodoViewModel = hiltViewModel(),
) {
  val children by viewModel.subtasks.collectAsState()
  val byTask=remember(children) { children.groupBy { it.taskId } }
  val tasks by viewModel.tasks.collectAsState()
  val lists by viewModel.lists.collectAsState()
  val error by viewModel.error.collectAsState()
  var editor by remember { mutableStateOf<TaskEntity?>(null) }
  var editing by remember { mutableStateOf(false) }
  var selectedList by remember { mutableLongStateOf(0) }
  var query by remember { mutableStateOf("") }
  var search by remember { mutableStateOf(false) }
  var group by remember { mutableStateOf("All") }
  var sort by remember { mutableStateOf("Time") }
  var listEditor by remember { mutableStateOf<TaskListEntity?>(null) }
  var createList by remember { mutableStateOf(false) }
  var deleteList by remember { mutableStateOf<TaskListEntity?>(null) }
  val drawer = rememberDrawerState(DrawerValue.Closed)
  val scope = rememberCoroutineScope()
  val focusManager = LocalFocusManager.current
  val keyboard = LocalSoftwareKeyboardController.current
  LaunchedEffect(startNew) {
    if (startNew) {
      editor = null
      editing = true
      onNewConsumed()
    }
  }
  BackHandler(editing) { editing = false }
  if (error != null)
    AlertDialog(
      onDismissRequest = { viewModel.error.value = null },
      title = { Text("Task update") },
      text = { Text(error!!) },
      confirmButton = { TextButton({ viewModel.error.value = null }) { Text("OK") } },
    )
  if (editing) {
    TaskEditor(editor, lists, selectedList.takeIf { it > 0 } ?: 1, viewModel, { editing = false })
    return
  }
  if (selectedList > 0 && lists.none { it.id == selectedList } && lists.isNotEmpty())
    selectedList = 0
  ModalNavigationDrawer(
    drawerState = drawer,
    drawerContent = {
      ModalDrawerSheet(drawerContainerColor = Bg, modifier = Modifier.width(310.dp)) {
        Column(
          Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("Focus Sanctuary", style = MaterialTheme.typography.headlineSmall)
          Text("Your local workspace · ${lists.size} lists", color = Blue, fontSize = 12.sp)
          PrimaryButton("＋ Create new list", { createList = true }, color = Blue)
          Spacer(Modifier.height(6.dp))
          Text("WORKSPACE LISTS", color = TextMuted, fontSize = 11.sp, letterSpacing = 1.sp)
          DrawerListRow(
            "All lists",
            tasks.count { !it.completed },
            selectedList == 0L,
            Blue,
            {
              selectedList = 0
              scope.launch { drawer.close() }
            },
          )
          lists.forEach { list ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(Modifier.weight(1f)) {
                DrawerListRow(
                  list.name,
                  tasks.count { it.listId == list.id && !it.completed },
                  selectedList == list.id,
                  Color(list.color),
                  {
                    selectedList = list.id
                    scope.launch { drawer.close() }
                  },
                )
              }
              IconButton({ listEditor = list }) {
                Icon(Icons.Outlined.Edit, "Edit ${list.name}", modifier = Modifier.size(18.dp))
              }
              if (list.id != 1L)
                IconButton({ deleteList = list }) {
                  Icon(
                    Icons.Outlined.DeleteOutline,
                    "Delete ${list.name}",
                    modifier = Modifier.size(18.dp),
                  )
                }
            }
          }
          Text("Everything is saved on this device.", color = TextMuted, fontSize = 11.sp)
        }
      }
    },
  ) {
    Column(
      Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilledTonalButton(
          { scope.launch { drawer.open() } },
          modifier = Modifier.weight(1f, fill = false),
          colors = ButtonDefaults.filledTonalButtonColors(containerColor = Card),
          contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
          Icon(Icons.Outlined.Menu, "Open lists", tint = Blue)
          Spacer(Modifier.width(8.dp))
          Text(
            lists.find { it.id == selectedList }?.name ?: "All Tasks",
            Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.width(6.dp))
          Text("${tasks.count { !it.completed }}", color = Blue)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton({
            search = !search
            if (!search) query = ""
            focusManager.clearFocus()
            keyboard?.hide()
          }) {
            Icon(Icons.Outlined.Search, "Search tasks", tint = Blue)
          }
          IconButton(
            { sort = if (sort == "Time") "Name" else "Time" },
            Modifier.semantics { stateDescription = "Sort by $sort" },
          ) {
            Icon(Icons.AutoMirrored.Outlined.Sort, "Change sort order", tint = Blue)
          }
        }
      }
      if (search)
        OutlinedTextField(
          query,
          { query = it },
          Modifier.fillMaxWidth(),
          placeholder = { Text("Search titles and notes") },
          singleLine = true,
          trailingIcon = {
            IconButton({
              query = ""
              search = false
              focusManager.clearFocus()
              keyboard?.hide()
            }) {
              Icon(Icons.Outlined.Close, "Close search")
            }
          },
          shape = RoundedCornerShape(18.dp),
        )
      Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
      ) {
        listOf("All", "Today", "Tomorrow", "Upcoming", "No Time").forEach { label ->
          Pill(label, Blue, group == label, { group = label })
        }
      }
      val filtered =
        tasks
          .filter {
            it.completed == (group == "Completed") &&
              (selectedList == 0L || it.listId == selectedList) &&
              (query.isBlank() ||
                it.title.contains(query, true) ||
                it.notes.contains(query, true)) &&
              (group == "All" || TaskDates.group(it.scheduledAt, it.completed) == group)
          }
          .let { if (sort == "Name") it.sortedBy { task -> task.title.lowercase() } else it }
      LazyColumn(
        Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(bottom = 6.dp),
      ) {
        if (filtered.isEmpty())
          item {
            EmptyState(
              if (group == "Completed") "No completed tasks." else "No remaining tasks.",
              if (group == "Completed") "Finished tasks will appear here."
              else "Add a task or choose another filter.",
              "＋ Add task",
              {
                editor = null
                editing = true
              },
            )
          }
        listOf("Pinned", "Overdue", "Today", "Tomorrow", "Upcoming", "No Time", "Completed").forEach { label
          ->
          val rows = filtered.filter { if(label=="Pinned")it.isPinned&&!it.completed else (it.completed||!it.isPinned)&&TaskDates.group(it.scheduledAt,it.completed)==label }
          if (rows.isNotEmpty()) {
            item {
              Text(
                "${label.uppercase()} · ${rows.size}",
                color = if (label == "Overdue") Rose else TextMuted,
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 2.dp),
              )
            }
            items(rows, key = { it.id }) { task ->
              TaskRow(
                task,
                lists.find { it.id == task.listId },
                byTask[task.id].orEmpty(),
                { viewModel.togglePin(task) },
                { viewModel.toggle(task) },
                {
                  editor = task
                  editing = true
                },
              )
            }
          }
        }
      }
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Pill("Completed", Blue, group == "Completed") {
          group = if (group == "Completed") "All" else "Completed"
        }
        CircleIcon(
          Icons.Outlined.Add,
          "New task",
          {
            focusManager.clearFocus()
            keyboard?.hide()
            editor = null
            editing = true
          },
          Bg,
          Purple,
        )
      }
    }
  }
  if (createList || listEditor != null)
    ListEditor(
      listEditor,
      {
        createList = false
        listEditor = null
      },
    ) {
      viewModel.saveList(it)
      createList = false
      listEditor = null
    }
  deleteList?.let { list ->
    AlertDialog(
      onDismissRequest = { deleteList = null },
      title = { Text("Delete ${list.name}?") },
      text = { Text("Move its tasks to Default, or permanently delete this list and its tasks.") },
      confirmButton = {
        TextButton({
          viewModel.deleteList(list, false)
          deleteList = null
        }) {
          Text("Move to Default")
        }
      },
      dismissButton = {
        TextButton({
          viewModel.deleteList(list, true)
          deleteList = null
        }) {
          Text("Delete tasks", color = Rose)
        }
      },
    )
  }
}

@Composable
private fun DrawerListRow(
  name: String,
  count: Int,
  selected: Boolean,
  color: Color,
  onClick: () -> Unit,
) {
  Row(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(if (selected) CardRaised else Bg)
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 17.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(Icons.Outlined.Folder, null, tint = color)
    Text(name, Modifier.weight(1f).padding(start = 10.dp))
    Text("$count", color = color)
  }
}

@Composable
private fun TaskRow(task: TaskEntity, list: TaskListEntity?, children: List<TaskSubtaskEntity>, pin:()->Unit, toggle: () -> Unit, edit: () -> Unit) {
  Row(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(Card)
      .clickable(onClick = edit)
      .heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      Modifier.width(4.dp)
        .height(34.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(if (task.completed) CardRaised else Color(list?.color ?: 0xFF9FC4FF))
    )
    Checkbox(task.completed, { toggle() }, colors = CheckboxDefaults.colors(checkedColor = Blue))
    Column(
      Modifier.weight(1f).padding(vertical = 4.dp),
    ) {
      Text(
        task.title,
        color = if (task.completed) TextMuted else TextPrimary,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        textDecoration = if (task.completed) TextDecoration.LineThrough else null,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Icon(
          if (task.completed) Icons.Outlined.CheckCircle else Icons.Outlined.Schedule,
          null,
          Modifier.size(14.dp),
          tint = TextMuted,
        )
        Text(
          task.scheduledAt?.let {
            Instant.ofEpochMilli(it)
              .atZone(ZoneId.systemDefault())
              .format(DateTimeFormatter.ofPattern("EEE · h:mm a"))
          } ?: "No time",
          fontSize = 11.sp,
          color = TextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (task.scheduledAt != null && task.alarmEnabled)
          Icon(
            Icons.Outlined.NotificationsActive,
            "Alarm enabled",
            Modifier.size(13.dp),
            tint = Blue,
          )
        if (children.isNotEmpty()) {
          Text(
            "${children.count { it.isCompleted }}/${children.size} subtasks",
            fontSize = 10.sp,
            color = Blue,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
    IconButton(pin) { Icon(Icons.Outlined.PushPin,if(task.isPinned)"Unpin task" else "Pin task",tint=if(task.isPinned)Purple else TextMuted,modifier=Modifier.size(17.dp)) }
    Text(
      list?.name ?: "Default",
      fontSize = 10.sp,
      color = if (task.completed) TextMuted else Color(list?.color ?: 0xFF9FC4FF),
      modifier =
        Modifier.padding(end = 8.dp)
          .widthIn(max = 76.dp)
          .clip(CircleShape)
          .background(CardRaised)
          .padding(horizontal = 9.dp, vertical = 4.dp),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun ListEditor(
  initial: TaskListEntity?,
  dismiss: () -> Unit,
  save: (TaskListEntity) -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name ?: "") }
  var color by remember { mutableLongStateOf(initial?.color ?: 0xFF9FC4FF) }
  AlertDialog(
    onDismissRequest = dismiss,
    title = { Text(if (initial == null) "New list" else "Edit list") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text("List name") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(0xFF9FC4FF, 0xFFCCB9FF, 0xFFF5BE89, 0xFF72DEB5, 0xFFFF6980).forEach { c ->
            Box(
              Modifier.size(36.dp).clip(CircleShape).background(Color(c)).clickable { color = c },
              contentAlignment = Alignment.Center,
            ) {
              if (color == c) Icon(Icons.Outlined.Check, "Selected color", tint = Bg)
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        { save((initial ?: TaskListEntity(name = "")).copy(name = name.trim(), color = color)) },
        enabled = name.isNotBlank(),
      ) {
        Text("Save")
      }
    },
    dismissButton = { TextButton(dismiss) { Text("Cancel") } },
  )
}

@Composable
fun AlarmWarnings() {
  val context = LocalContext.current
  val notifications = context.getSystemService(NotificationManager::class.java)
  val audio = context.getSystemService(AudioManager::class.java)
  val disabled = !notifications.areNotificationsEnabled()
  val silent = audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0
  if (disabled || silent)
    Row(
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(Blue.copy(alpha = .10f))
        .padding(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(Icons.Outlined.NotificationsNone, null, tint = Blue, modifier = Modifier.size(18.dp))
      Text(
        if (disabled) "Notifications are disabled. Enable task alerts."
        else "Alarm volume is zero. Review sound settings.",
        fontSize = 10.sp,
        color = Blue,
        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
      )
      TextButton({
        context.startActivity(
          if (disabled)
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
              .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          else Intent(Settings.ACTION_SOUND_SETTINGS)
        )
      }) {
        Text("Settings", fontSize = 10.sp)
      }
    }
}
