package com.focusly.app.feature.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.backup.*
import com.focusly.app.core.designsystem.*
import com.focusly.app.core.export.DocumentFiles
import com.focusly.app.core.security.*
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SavedBackup(val uri: Uri, val format: BackupFormat)
data class BackupUiState(val busy: Boolean = false, val message: String? = null, val preview: BackupPreview? = null,
  val saved: SavedBackup? = null, val safety: java.io.File? = null, val folder: Uri? = null)

@HiltViewModel
class BackupViewModel @Inject constructor(@ApplicationContext private val context: Context, private val backup: FullBackup,
  val security: SecurityController) : ViewModel() {
  val state = MutableStateFlow(BackupUiState())
  private val prefs = context.getSharedPreferences("drive_backup", Context.MODE_PRIVATE)
  init { state.value = state.value.copy(folder = prefs.getString("tree", null)?.let(Uri::parse)) }
  fun setFolder(uri: Uri) {
    runCatching {
      context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
      prefs.edit().putString("tree", uri.toString()).apply()
      state.value = state.value.copy(folder = uri, message = "Backup folder selected. After reinstall, select it again to restore.")
    }.onFailure { state.value = state.value.copy(message = "Could not keep access to that folder. Please choose another folder.") }
  }
  fun backupToFolder() { val tree = state.value.folder ?: return; viewModelScope.launch {
    state.value = state.value.copy(busy = true, message = "Creating complete JSON backup…")
    runCatching {
      withContext(Dispatchers.IO) {
        val name = "Focusly-${java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(java.time.LocalDateTime.now())}.json"
        // SAF createDocument needs a document URI for the selected directory, not
        // the tree URI returned by ACTION_OPEN_DOCUMENT_TREE.
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val doc = DocumentsContract.createDocument(context.contentResolver, parent, BackupFormat.JSON.mimeType, name) ?: error("Could not create a file in the selected folder.")
        val output = context.contentResolver.openOutputStream(doc, "w") ?: error("Cannot write to the selected folder.")
        output.use { backup.create(it, BackupFormat.JSON) }
        doc
      }
    }.onSuccess { state.value = state.value.copy(busy = false, message = "Full backup saved in the selected folder.") }
      .onFailure { state.value = state.value.copy(busy = false, message = it.message ?: "Backup failed. Check folder access and available space.") }
  } }
  fun restoreLatest() { val tree = state.value.folder ?: return; viewModelScope.launch {
    state.value = state.value.copy(busy = true, message = "Finding the newest backup…")
    runCatching { withContext(Dispatchers.IO) {
      val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
      val files = mutableListOf<Pair<Uri, Long>>()
      context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { cursor ->
        val id = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val name = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val modified = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        while (cursor.moveToNext()) if (cursor.getString(name)?.endsWith(".json", true) == true)
          files += DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(id)) to if (modified >= 0) cursor.getLong(modified) else 0L
      } ?: error("Cannot list the selected folder.")
      val newest = files.maxByOrNull { it.second }?.first ?: error("No JSON backups found in this folder.")
      val preview = (context.contentResolver.openInputStream(newest) ?: error("Cannot open the newest backup file.")).use { backup.inspect(it) }
      state.value = BackupUiState(preview = preview, folder = tree, message = "Newest backup validated. Review its contents before replacing app data.")
    } }.onFailure { state.value = state.value.copy(busy = false, message = "Could not restore latest backup: ${it.message ?: "folder access failed"}") }
  } }
  fun authorize(activity: FragmentActivity?, action: () -> Unit) { viewModelScope.launch {
    val safetyPreview = state.value.safety?.let { withContext(Dispatchers.IO) { it.inputStream().use { input -> backup.inspect(input) } } }
    val required = backup.requiresAuthentication(state.value.preview ?: safetyPreview)
    if (security.state.value.accessible("backup", required)) action()
    else if (activity != null) security.authenticate(activity, "backup", action)
    else state.value = state.value.copy(message = "Open and unlock Focusly before continuing.")
  } }
  fun create(uri: Uri, format: BackupFormat) { viewModelScope.launch {
    state.value = state.value.copy(busy = true, message = "Creating a complete local backup…")
    runCatching { DocumentFiles.write(context, uri) { backup.create(it, format) } }
      .onSuccess { state.value = BackupUiState(message = "Full backup saved. Keep the file somewhere you can access after reinstalling.", saved = SavedBackup(uri, format)) }
      .onFailure { state.value = state.value.copy(busy = false, message = it.message ?: "Backup failed.") }
  } }
  fun inspect(uri: Uri) { viewModelScope.launch {
    state.value = state.value.copy(busy = true, message = "Validating backup and relationships…", preview = null)
    runCatching { withContext(Dispatchers.IO) {
      (context.contentResolver.openInputStream(uri) ?: error("Cannot open this backup.")).use { backup.inspect(it) }
    } }.onSuccess { state.value = BackupUiState(preview = it) }
      .onFailure { state.value = BackupUiState(message = it.message ?: "Invalid backup.", folder = state.value.folder) }
  } }
  fun dismissPreview() { state.value = state.value.copy(preview = null) }
  fun restore(merge: Boolean) {
    val preview = state.value.preview ?: return
    viewModelScope.launch {
      state.value = state.value.copy(busy = true, preview = null, message = "Restoring records and recreating reminders…")
      runCatching { backup.restore(preview, merge) }
      .onSuccess { state.value = BackupUiState(message = "Restored ${it.records} records. ${if (it.remindersRestored) "Reminders recreated." else "Check reminder access in Settings."} Android permissions must be granted again when needed.", safety = it.safetyFile, folder = state.value.folder) }
        .onFailure { state.value = BackupUiState(message = "Restore rolled back: ${it.message}") }
    }
  }
  fun exportSafety(uri: Uri) { val source = state.value.safety ?: return; viewModelScope.launch {
    state.value = state.value.copy(busy = true)
    runCatching { DocumentFiles.write(context, uri) { output -> backup.exportSafety(source,output) } }
      .onSuccess { state.value = state.value.copy(busy = false, saved = SavedBackup(uri, BackupFormat.ARCHIVE), message = "Pre-restore safety backup exported.") }
      .onFailure { state.value = state.value.copy(busy = false, message = it.message) }
  } }
}

@Composable
fun BackupScreen(onBack: () -> Unit, vm: BackupViewModel = hiltViewModel()) {
  val state by vm.state.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val activity = context.fragmentActivity()
  val security by vm.security.state.collectAsStateWithLifecycle()
  val createCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupFormat.CSV.mimeType)) { uri ->
    uri?.let { vm.authorize(activity) { vm.create(it, BackupFormat.CSV) } }
  }
  val createArchive = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupFormat.ARCHIVE.mimeType)) { uri ->
    uri?.let { vm.authorize(activity) { vm.create(it, BackupFormat.ARCHIVE) } }
  }
  val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::inspect) }
  val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(vm::setFolder) }
  val safety = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupFormat.ARCHIVE.mimeType)) { uri -> uri?.let { vm.authorize(activity) { vm.exportSafety(it) } } }
  LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    item { TextButton(onBack) { Text("‹  Backup & Restore", color = Purple) } }
    item { AppCard {
      SectionLabel("Google Drive backup folder")
      Text(state.folder?.let { "Folder selected. If Focusly is reinstalled, select the folder again." } ?: "Choose a folder in Google Drive or another document provider. Android will ask you to grant access.", color = TextMuted)
      TextButton({ folderPicker.launch(null) }, enabled = !state.busy) { Text(if (state.folder == null) "Choose backup folder" else "Change folder") }
      PrimaryButton("Back up now", vm::backupToFolder, enabled = !state.busy && state.folder != null)
      TextButton(vm::restoreLatest, enabled = !state.busy && state.folder != null) { Text("Restore latest backup") }
      Text("Restore replaces all current app data and settings. You will review the backup and confirm before replacement.", color = TextMuted)
    } }
    item { AppCard {
      Text("Back up all Focusly data", style = MaterialTheme.typography.headlineSmall)
      Text("Save your records, history, and settings in one file. Keep the original in Downloads or a location you can access after reinstalling.", color = TextMuted)
      PrimaryButton("Export Full Backup CSV", { createCsv.launch("Focusly-backup-${LocalDate.now()}.csv") }, enabled = !state.busy)
      TextButton({ createArchive.launch("Focusly-${LocalDate.now()}.focuslybackup") }, enabled = !state.busy) { Text("Export ZIP Backup") }
      Text("Anyone with the file can read your backup. Save it in a private location.", color = TextMuted)
    } }
    item { AppCard {
      SectionLabel("Restore a saved backup")
      Text("Choose your Focusly backup CSV or .focuslybackup file. After reinstalling, choose Replace Existing to restore your saved data.", color = TextMuted)
      PrimaryButton("Import Backup File", { restore.launch(arrayOf("text/csv", "application/zip", "application/octet-stream", "*/*")) }, enabled = !state.busy, color = Blue)
      Text("Android permissions such as notifications and Usage Access need to be granted again after reinstalling.", color = TextMuted)
    } }
    if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Purple) }
      (state.message ?: security.error)?.let { message -> item { AppCard {
      Text(message)
      state.saved?.let { saved -> Row {
        TextButton({ DocumentFiles.open(context, saved.uri, saved.format.mimeType) }) { Text("Open") }
        TextButton({ DocumentFiles.share(context, saved.uri, saved.format.mimeType) }) { Text("Share") }
        TextButton({ vm.state.value = vm.state.value.copy(saved = null) }) { Text("Done") }
      } }
      if (state.safety != null) TextButton({ safety.launch("Focusly-before-restore.focuslybackup") }) { Text("Export Safety Backup") }
    } } }
    item { Spacer(Modifier.height(24.dp)) }
  }
  state.preview?.let { preview -> AlertDialog(
    onDismissRequest = vm::dismissPreview,
    title = { Text("Review Backup") },
    text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("${preview.createdAt}\nFocusly ${preview.appVersion} · Format ${preview.schemaVersion}")
      Text("${preview.totalRecords} records across ${preview.counts.size} tables")
      Text(preview.counts.filterValues { it > 0 }.entries.joinToString("\n") { "${it.key.replace('_', ' ')}: ${it.value}" }, color = TextMuted)
      Text("Replacing permanently replaces all current app records and settings with this backup. A safety copy is made first. Confirm only if you want to replace current data.")
    } },
    confirmButton = { TextButton({ vm.authorize(activity) { vm.restore(false) } }) { Text("Confirm replace") } },
    dismissButton = { Row {
      TextButton(vm::dismissPreview) { Text("Cancel") }
      TextButton({ vm.authorize(activity) { vm.restore(true) } }) { Text("Merge") }
    } },
  ) }
}
