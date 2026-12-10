package com.focusly.app.feature.export

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.database.FocuslyDatabase
import com.focusly.app.core.designsystem.*
import com.focusly.app.core.export.*
import com.focusly.app.core.security.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@HiltViewModel
class ExportViewModel @Inject constructor(@ApplicationContext private val context: Context,
  val exporter: ExportRepository, db: FocuslyDatabase, val security: SecurityController) : ViewModel() {
  val habits = db.dao().habits().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val busy = MutableStateFlow(false)
  val message = MutableStateFlow<String?>(null)
  val saved = MutableStateFlow<Uri?>(null)
  fun write(uri: Uri, kind: ExportKind, from: LocalDate, through: LocalDate, habitId: Long?) { viewModelScope.launch {
    busy.value = true; message.value = "Creating ${kind.title}…"
    runCatching { withContext(Dispatchers.IO) {
      (context.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot write to this destination.")).use { exporter.write(kind, from, through, habitId, it) }
    } }.onSuccess { saved.value = uri; message.value = "Export saved." }
      .onFailure { message.value = it.message ?: "Export failed." }
    busy.value = false
  } }
}

@Composable
fun ExportScreen(onBack: () -> Unit, vm: ExportViewModel = hiltViewModel(), onBackup: () -> Unit = {}) {
  val context = LocalContext.current
  val activity = context.fragmentActivity()
  val scope = rememberCoroutineScope()
  val busy by vm.busy.collectAsStateWithLifecycle()
  val message by vm.message.collectAsStateWithLifecycle()
  val saved by vm.saved.collectAsStateWithLifecycle()
  val habits by vm.habits.collectAsStateWithLifecycle()
  var kind by remember { mutableStateOf(ExportKind.HABITS) }
  var from by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1).toString()) }
  var through by remember { mutableStateOf(LocalDate.now().toString()) }
  var habitId by remember { mutableStateOf<Long?>(null) }
  var exportRequest by remember { mutableStateOf<Triple<ExportKind, LocalDate, LocalDate>?>(null) }
  fun writeSelected(uri: Uri) {
    val request = exportRequest ?: return
    scope.launch {
      val (selected, start, end) = request
      val area = ExportAccessPolicy.area(selected)
      val private = vm.exporter.hasPrivateRecords(selected)
      if (vm.security.state.value.protected(area, private)) {
        if (activity != null) vm.security.authenticate(activity, area) { vm.write(uri, selected, start, end, habitId) }
      } else vm.write(uri, selected, start, end, habitId)
    }
  }
  val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(::writeSelected) }
  val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { it?.let(::writeSelected) }
  LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    item { TextButton(onBack) { Text("‹  Export Center", color = Purple) } }
    item { AppCard {
      Text("Your data, your destination", style = MaterialTheme.typography.headlineSmall)
      Text("Choose an inclusive period. UTF-8 exports preserve Bangla and multiline notes. Focus durations are milliseconds; money is BDT.", color = TextMuted)
      OutlinedTextField(from, { from = it }, Modifier.fillMaxWidth(), label = { Text("From · YYYY-MM-DD") }, singleLine = true)
      OutlinedTextField(through, { through = it }, Modifier.fillMaxWidth(), label = { Text("Through · YYYY-MM-DD") }, singleLine = true)
    } }
    item { AppCard {
      SectionLabel("Choose format")
      ExportKind.entries.forEach { selected -> Row(Modifier.fillMaxWidth()) {
        RadioButton(kind == selected, { kind = selected })
        TextButton({ kind = selected }) { Text(selected.title) }
      } }
      if (kind == ExportKind.HABITS) {
        var menu by remember { mutableStateOf(false) }
        Box { TextButton({ menu = true }) { Text(habits.firstOrNull { it.id == habitId }?.name ?: "All habits") }
          DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text("All habits") }, { habitId = null; menu = false })
            habits.forEach { habit -> DropdownMenuItem({ Text(habit.name) }, { habitId = habit.id; menu = false }) }
          }
        }
      }
      PrimaryButton("Choose Destination & Export", {
        runCatching { val start = LocalDate.parse(from); val end = LocalDate.parse(through); require(!end.isBefore(start)); exportRequest = Triple(kind,start,end)
          val filename = "Focusly-${kind.name.lowercase()}-$start-${end}.${kind.extension}"
          if (kind.extension == "pdf") pdf.launch(filename) else csv.launch(filename)
        }.onFailure { vm.message.value = "Enter valid ISO dates with the end after the start." }
      }, enabled = !busy)
      Text("Private records and protected modules require device authentication after selecting a file.", color = TextMuted)
    } }
    item { AppCard {
      SectionLabel("Full Backup & Restore")
      Text("Save all records and settings in one restorable CSV backup.", color = TextMuted)
      PrimaryButton("Full Backup", onBackup)
      TextButton(onBackup) { Text("Restore Backup") }
    } }
    if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Purple) }
    message?.let { item { AppCard {
      Text(it)
      saved?.let { uri -> Row {
        val mime = if (exportRequest?.first?.extension == "pdf") "application/pdf" else "text/csv"
        TextButton({ DocumentFiles.open(context, uri, mime) }) { Text("Open") }
        TextButton({ DocumentFiles.share(context, uri, mime) }) { Text("Share") }
        TextButton({ vm.saved.value = null }) { Text("Done") }
      } }
    } } }
    item { Spacer(Modifier.height(24.dp)) }
  }
}
