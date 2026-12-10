package com.focusly.app.feature.home

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.designsystem.*
import com.focusly.app.feature.finance.FinanceMath
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(onNavigate:(String)->Unit,viewModel:HomeViewModel=hiltViewModel()) {
  val security by viewModel.securityState.collectAsStateWithLifecycle()
  val tools by viewModel.tools.collectAsStateWithLifecycle()
  val spending by viewModel.spending.collectAsStateWithLifecycle()
  val pulse by viewModel.pulse.collectAsStateWithLifecycle()
  LaunchedEffect(Unit) { while(true) { viewModel.refreshDate(); kotlinx.coroutines.delay(60000) } }
  val today=LocalDate.now()
  val height=156.dp*LocalDensity.current.fontScale.coerceAtLeast(1f)
  androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
    item("greeting") { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) { Text(when(LocalTime.now().hour) { in 5..11->"Good Morning";in 12..17->"Good Afternoon";else->"Good Evening" },style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold)
        Text("Ready to make today count?",color=TextMuted,fontSize=13.sp)
        Text(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),color=Purple,fontSize=11.sp) }
      Icon(Icons.Outlined.Spa,"Your sanctuary",tint=Purple,modifier=Modifier.size(34.dp))
    } }
    item("core1") { Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
      ModuleCard("Tasks","${pulse.tasks.active} tasks • ${pulse.tasks.dueToday} due today",Icons.Outlined.Checklist,Blue,Modifier.weight(1f),"${pulse.tasks.doneToday} done",{onNavigate("tasks")},progress=if(pulse.tasks.total==0)0f else (pulse.tasks.total-pulse.tasks.active).toFloat()/pulse.tasks.total,height=height)
      ModuleCard("Habits","${pulse.completedHabits} of ${pulse.habits} completed",Icons.Outlined.LocalFireDepartment,Purple,Modifier.weight(1f),"DAILY",{onNavigate("habits")},height=height)
    } }
    item("core2") { Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
      FocusHomeCard(viewModel,Modifier.weight(1f),height){onNavigate("focus")}
      SoundHomeCard(viewModel,Modifier.weight(1f),height){onNavigate("sounds")}
    } }
    item("tools-label") { Column { SectionLabel("Life Tools"); Text("Unified personal life systems", color = TextMuted, fontSize = 11.sp) } }
    item("tools1") { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      ModuleCard("Notes", "${tools.notes} notes", Icons.Outlined.EditNote, Rose, Modifier.weight(1f), "WRITE", { onNavigate("notes") }, height = height)
      val spendingLabel = if (security.accessible("finance")) "${FinanceMath.formatMoney(spending.expenseMinor)} spent this month" else "Unlock your private finance"
      ModuleCard("Finance", spendingLabel, Icons.Outlined.AccountBalanceWallet, Color(0xFF14CAA0), Modifier.weight(1f), "LOCAL", { onNavigate("finance") }, height = height)
    } }
    item("tools2") { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      ModuleCard("Goals", "${tools.goals} active goals", Icons.Outlined.Flag, Peach, Modifier.weight(1f), "PROGRESS", { onNavigate("goals") }, height = height)
      ModuleCard("Calendar", "${pulse.tasks.dueToday} tasks due today", Icons.Outlined.CalendarMonth, Blue, Modifier.weight(1f), "TODAY", { onNavigate("calendar") }, height = height)
    } }
    item("tools3") { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      ModuleCard("Digital Detox", "Screen time & mindful breaks", Icons.Outlined.PhonelinkLock, Blue, Modifier.weight(1f), "WELLNESS", { onNavigate("detox") }, height = height)
      ModuleCard("Bookmarks", "${tools.bookmarks} links • ${tools.unread} unread", Icons.Outlined.Bookmarks, Purple, Modifier.weight(1f), "SAVED", { onNavigate("bookmarks") }, height = height)
    } }
    item("insights-label") { SectionLabel("Insights & Data") }
    item("insights1") { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      ModuleCard("Reviews", "Weekly & monthly progress", Icons.Outlined.Insights, Purple, Modifier.weight(1f), "REFLECT", { onNavigate("reviews") }, height = height)
      ModuleCard("Focus Stats", "History, streaks & charts", Icons.Outlined.QueryStats, Peach, Modifier.weight(1f), "FOCUS", { onNavigate("focus-stats") }, height = height)
    } }
    item("data-tools") { AppCard(Modifier.fillMaxWidth()) {
      listOf("Export Center" to "export", "Backup & Restore" to "backup", "Widgets" to "widgets", "Security" to "security").forEach { (label, route) ->
        Row(Modifier.fillMaxWidth().clickable { onNavigate(route) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(label, modifier = Modifier.weight(1f))
          Icon(Icons.Outlined.ChevronRight, null, tint = TextMuted)
        }
      }
    } }
    item("quote") { AppCard(Modifier.fillMaxWidth()) {
      Text("“Small steps daily create effortless momentum.”", fontSize = 12.sp)
      Text("Your personal sanctuary · Always offline", fontSize = 10.sp, color = TextMuted)
    } }
  }
}
@Composable private fun FocusHomeCard(vm:HomeViewModel,modifier:Modifier,height:Dp,onClick:()->Unit) {
  val focus by vm.focus.collectAsStateWithLifecycle();val now by vm.focusNow.collectAsStateWithLifecycle();val settings by vm.focusSettings.collectAsStateWithLifecycle()
  ModuleCard("Focus",if(focus.status==com.focusly.app.feature.focus.FocusStatus.RUNNING)"${com.focusly.app.feature.focus.FocusMath.timeLabel(com.focusly.app.feature.focus.FocusMath.remaining(focus,now))} remaining" else "${settings.workMinutes} min session",Icons.Outlined.HourglassTop,Peach,modifier,"READY TO FLOW",onClick,height=height)
}
@Composable private fun SoundHomeCard(vm:HomeViewModel,modifier:Modifier,height:Dp,onClick:()->Unit) {
  val audio by vm.audioState.collectAsStateWithLifecycle();val mixes by vm.mixes.collectAsStateWithLifecycle()
  ModuleCard("Sleep Sounds",if(audio.tracks.isNotEmpty())"${audio.tracks.size} sounds ${if(audio.sleepPlaying)"playing" else "selected"}" else mixes.firstOrNull()?.name?:"Your quiet place",Icons.Outlined.NightsStay,Purple,modifier,"MIX & UNWIND",onClick,true,height=height)
}

@Composable
private fun ModuleCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  color: Color,
  modifier: Modifier,
  badge: String,
  onClick: () -> Unit,
  night: Boolean = false,
  progress: Float = 0f,
  height: Dp = 194.dp,
) {
  Column(
    modifier
      .height(height)
      .clip(RoundedCornerShape(26.dp))
      .background(
        Brush.linearGradient(
          if (night) listOf(Color(0xFF261A41), Card) else listOf(color.copy(alpha = .12f), Card)
        )
      )
      .clickable(onClick = onClick)
      .padding(16.dp),
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        Modifier.size(42.dp).clip(RoundedCornerShape(15.dp)).background(color.copy(alpha = .16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(icon, null, tint = color)
      }
      Text(if (badge.length < 8) badge else "✦", color = color, fontSize = 10.sp)
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Text(title, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.6).sp)
      Text(subtitle, fontSize = 12.sp, color = TextMuted, maxLines = 2)
      if (title == "Tasks")
        LinearProgressIndicator(
          progress = { progress },
          Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
          color = color,
          trackColor = CardRaised,
        )
      else Text(badge, color = color, fontSize = 9.sp, letterSpacing = .8.sp)
    }
  }
}

