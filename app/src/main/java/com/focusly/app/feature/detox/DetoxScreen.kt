package com.focusly.app.feature.detox

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import com.focusly.app.core.usage.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.*
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@HiltViewModel
class DetoxViewModel @Inject constructor(val provider: AndroidUsageProvider, private val db: FocuslyDatabase,
  private val controller: DetoxController) : ViewModel() {
  val report = MutableStateFlow(UsageReport(false, false))
  val previous = MutableStateFlow<UsageReport?>(null)
  val busy = MutableStateFlow(false)
  val error = MutableStateFlow<String?>(null)
  val period = MutableStateFlow("Today")
  val sessions = db.lifeDao().detoxSessions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val quotas = db.lifeDao().appQuotas().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val now = flow { while (true) { emit(System.currentTimeMillis()); delay(1000) } }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), System.currentTimeMillis())
  private var refreshJob: Job? = null
  init { refresh(); viewModelScope.launch { controller.restoreScheduling() } }
  fun refresh(selected: String = period.value) {
    period.value = selected
    refreshJob?.cancel(); refreshJob = viewModelScope.launch {
      busy.value = true; error.value = null
      runCatching {
        val today = LocalDate.now()
        val start = when (selected) { "Week" -> today.minusDays(6); "Month" -> today.withDayOfMonth(1); else -> today }
        val days = java.time.temporal.ChronoUnit.DAYS.between(start, today) + 1
        report.value = provider.usage(start, today)
        previous.value = provider.usage(start.minusDays(days), start.minusDays(1))
      }.onFailure { if (it is CancellationException) throw it; error.value = it.message }
      busy.value = false
    }
  }
  fun start(minutes: Long) { viewModelScope.launch { runCatching { controller.start(minutes) }.onFailure { error.value = it.message } } }
  fun cancel() { viewModelScope.launch { controller.cancel() } }
  fun recheckQuotas() { viewModelScope.launch {
    runCatching { controller.check() }.onFailure { if (it is CancellationException) throw it; error.value = it.message }
  } }
  fun quota(app: AppUsage, limit: Int, enabled: Boolean = true) { viewModelScope.launch {
    require(limit in 1..1440)
    db.lifeDao().saveAppQuota(AppQuotaEntity(app.packageName, limit, enabled))
    controller.restoreScheduling(); controller.check()
  } }
}

@Composable
fun DetoxScreen(onBack: () -> Unit, vm: DetoxViewModel = hiltViewModel()) {
  val report by vm.report.collectAsStateWithLifecycle()
  val previous by vm.previous.collectAsStateWithLifecycle()
  val period by vm.period.collectAsStateWithLifecycle()
  val busy by vm.busy.collectAsStateWithLifecycle()
  val error by vm.error.collectAsStateWithLifecycle()
  val quotas by vm.quotas.collectAsStateWithLifecycle()
  val sessions by vm.sessions.collectAsStateWithLifecycle()
  val now by vm.now.collectAsStateWithLifecycle()
  val active = sessions.firstOrNull { it.status == "ACTIVE" }
  val context = LocalContext.current
  var notificationsAllowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
  var duration by remember { mutableStateOf("30") }
  var quotaApp by remember { mutableStateOf<AppUsage?>(null) }
  var quotaMinutes by remember { mutableStateOf("30") }
  val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
    notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
    if (notificationsAllowed) vm.recheckQuotas()
  }
  fun saveQuota(app: AppUsage, limit: Int, enabled: Boolean = true) {
    if (enabled && Build.VERSION.SDK_INT >= 33 && !notificationsAllowed) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    vm.quota(app,limit,enabled)
  }
  val lifecycle = LocalLifecycleOwner.current
  DisposableEffect(lifecycle) {
    val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) {
      notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
      vm.refresh()
      if (notificationsAllowed) vm.recheckQuotas()
    } }
    lifecycle.lifecycle.addObserver(observer)
    onDispose { lifecycle.lifecycle.removeObserver(observer) }
  }
  LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    item { TextButton(onBack) { Text("‹  Digital Detox", color = Purple) } }
    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Today", "Week", "Month").forEach { label -> Pill(label, selected = period == label) { vm.refresh(label) } } } }
    if (!report.hasAccess) item { AppCard {
      Text("See your actual screen time", style = MaterialTheme.typography.headlineSmall)
      Text("Usage Access lets Focusly read app foreground time and screen activity. It stays local and can be revoked in Android Settings.", color = TextMuted)
      PrimaryButton("Open Usage Access Settings", vm.provider::openAccessSettings)
      TextButton({ vm.refresh() }) { Text("Check Access Again") }
    } } else item { AppCard {
      SectionLabel("TOTAL APP FOREGROUND TIME", if (report.days.any { it.estimated }) "OS estimate" else "Local activity")
      Text(if (report.available) time(report.totalMillis) else "Unavailable", style = MaterialTheme.typography.headlineLarge)
      if (report.available) {
        Text("Daily average ${time(report.dailyAverageMillis)} · ${report.days.size} days", color = TextMuted)
        report.days.maxByOrNull { it.foregroundMillis }?.let { day ->
          Text("Highest usage day ${day.date} · ${time(day.foregroundMillis)}", color = Blue)
        }
      }
      previous?.takeIf { report.available && it.available }?.let { prior ->
        val change = report.totalMillis - prior.totalMillis
        Text("${if (change > 0) "+" else if (change < 0) "−" else ""}${time(kotlin.math.abs(change))} vs previous period", color = Purple)
      }
      report.message?.let { Text(it, color = TextMuted) }
      if (report.available && report.days.isNotEmpty()) {
        val bars = report.days.takeLast(7)
        val maximum = bars.maxOf { it.foregroundMillis }.coerceAtLeast(1)
        Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
          bars.forEach { day -> Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height((80f * day.foregroundMillis / maximum).coerceAtLeast(1f).dp).background(Purple, RoundedCornerShape(5.dp)))
            Text(day.date.dayOfMonth.toString(), color = TextMuted)
          } }
        }
      }
    } }
    if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Purple) }
    item { SectionLabel("App Quotas", "Advisory reminders") }
    if (!notificationsAllowed) item { AppCard {
      Text("Notifications are off. Quotas still track usage; reminders need Android notification access.", color = TextMuted)
      TextButton({ context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName)) }) { Text("Notification Settings") }
    } }
    items(report.topApps.take(30), key = { it.packageName }) { app ->
      val quota = quotas.firstOrNull { it.packageName == app.packageName }
      AppCard {
        Row(Modifier.fillMaxWidth()) {
          Column(Modifier.weight(1f)) { Text(app.name, style = MaterialTheme.typography.titleMedium); Text(time(app.foregroundMillis), color = TextMuted) }
          TextButton({ quotaApp = app; quotaMinutes = (quota?.limitMinutes ?: 30).toString() }) { Text(quota?.let { "${it.limitMinutes} min" } ?: "Set cap") }
          if (quota != null) Switch(quota.enabled, { saveQuota(app, quota.limitMinutes, it) })
        }
        if (quota != null) LinearProgressIndicator(progress = { (app.foregroundMillis.toFloat() / (quota.limitMinutes * 60_000L)).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = if (app.foregroundMillis >= quota.limitMinutes * 60_000L) Peach else Purple)
      }
    }
    item { AppCard {
      SectionLabel("A mindful screen break")
      Text("A commitment timer and a local reminder. Focusly does not block other apps.", color = TextMuted)
      if (active != null) {
        Text(time((active.endsAt-now).coerceAtLeast(0)), style = MaterialTheme.typography.headlineLarge)
        TextButton(vm::cancel) { Text("End Commitment") }
      } else {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(15, 30, 60, 120).forEach { minutes -> Pill("${minutes}m", selected = duration == minutes.toString()) { duration = minutes.toString() } } }
        OutlinedTextField(duration, { duration = it.filter(Char::isDigit).take(4) }, label = { Text("Custom minutes · 1–1440") }, modifier = Modifier.fillMaxWidth())
        PrimaryButton("Start Detox Commitment", {
          if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
          duration.toLongOrNull()?.takeIf { it in 1..1440 }?.let(vm::start)
        }, enabled = duration.toLongOrNull()?.let { it in 1..1440 } == true)
      }
      Text("${sessions.count { it.status == "COMPLETED" }} completed commitments · quota notifications may be delayed by Android background scheduling.", color = TextMuted)
      error?.let { Text(it, color = Rose) }
    } }
    item { Spacer(Modifier.height(24.dp)) }
  }
  quotaApp?.let { app -> AlertDialog(onDismissRequest = { quotaApp = null }, title = { Text("${app.name} daily quota") },
    text = { OutlinedTextField(quotaMinutes, { quotaMinutes = it.filter(Char::isDigit).take(4) }, label = { Text("Minutes · 1–1440") }) },
    confirmButton = { TextButton({ quotaMinutes.toIntOrNull()?.takeIf { it in 1..1440 }?.let { saveQuota(app, it); quotaApp = null } }, enabled = quotaMinutes.toIntOrNull()?.let { it in 1..1440 } == true) { Text("Save") } },
    dismissButton = { TextButton({ quotaApp = null }) { Text("Cancel") } }) }
}

private fun time(millis: Long): String { val minutes = millis / 60_000; return if (minutes >= 60) "${minutes/60}h ${minutes%60}m" else "${minutes}m" }
