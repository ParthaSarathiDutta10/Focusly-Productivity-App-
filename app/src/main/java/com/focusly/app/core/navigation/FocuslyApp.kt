package com.focusly.app.core.navigation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.navigation.compose.*
import com.focusly.app.R
import com.focusly.app.core.designsystem.*
import com.focusly.app.feature.focus.FocusScreen
import com.focusly.app.feature.habits.HabitsScreen
import com.focusly.app.feature.home.HomeScreen
import com.focusly.app.feature.settings.SettingsScreen
import com.focusly.app.feature.sounds.SoundsScreen
import com.focusly.app.feature.todo.TodoScreen
import com.focusly.app.feature.notes.*
import com.focusly.app.feature.finance.FinanceScreen
import com.focusly.app.feature.goals.GoalsScreen
import com.focusly.app.feature.bookmarks.BookmarksScreen
import com.focusly.app.feature.planner.PlannerScreen
import com.focusly.app.feature.insights.*
import com.focusly.app.feature.backup.BackupScreen
import com.focusly.app.feature.export.ExportScreen
import com.focusly.app.feature.detox.DetoxScreen
import com.focusly.app.feature.widgets.WidgetsScreen
import com.focusly.app.feature.security.SecuritySettingsScreen
import com.focusly.app.core.security.SecurityGate
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

private data class Destination(val route: String, val label: Int, val icon: ImageVector)

private val destinations =
  listOf(
    Destination("home", R.string.home, Icons.Outlined.Home),
    Destination("tasks", R.string.tasks, Icons.Outlined.CheckBox),
    Destination("habits", R.string.habits, Icons.Outlined.Autorenew),
    Destination("focus", R.string.focus, Icons.Outlined.Timer),
    Destination("finance", R.string.finance, Icons.Outlined.AccountBalanceWallet),
  )

@Composable
fun FocuslyApp(externalRoute: String? = null,onRouteConsumed:()->Unit={}) {
  val context=LocalContext.current
  SecurityGate("app",onBack={ (context as? android.app.Activity)?.finish() }) {
    FocuslyContent(externalRoute,onRouteConsumed)
  }
}
@HiltViewModel class NavigationActions @Inject constructor(private val focus:com.focusly.app.feature.focus.FocusController):ViewModel() {
  fun startFocus() {viewModelScope.launch {focus.resume()}}
}
@Composable private fun FocuslyContent(externalRoute:String?,onRouteConsumed:()->Unit,actions:NavigationActions=hiltViewModel()) {
  val nav = rememberNavController()
  val entry by nav.currentBackStackEntryAsState()
  val route = entry?.destination?.route ?: "home"
  var newTask by remember { mutableStateOf(false) }
  var newNote by remember { mutableStateOf(false) }
  var newHabit by remember { mutableStateOf(false) }
  var newExpense by remember { mutableStateOf(false) }
  val titles=mapOf("notes" to "Notes","sounds" to stringResource(R.string.sounds),"goals" to "Goals","calendar" to "Calendar","planner" to "Daily Planner","detox" to "Digital Detox","bookmarks" to "Bookmarks","reviews" to "Reviews","focus-stats" to "Focus Statistics","export" to "Export Center","backup" to "Backup & Restore","widgets" to "Widgets","security" to "Security","settings" to "Settings")
  var focusFullscreen by rememberSaveable { mutableStateOf(false) }
  val fullscreen = route == "focus" && focusFullscreen
  val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
  fun navigate(destination: String) {
    nav.navigate(destination) {
      popUpTo(nav.graph.startDestinationId) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }
  LaunchedEffect(externalRoute) {
    if(externalRoute!=null) {
      val destination=when(externalRoute) {
        "task_add"->{newTask=true;"tasks"}
        "note_add"->{newNote=true;"notes"}
        "habit_add"->{newHabit=true;"habits"}
        "expense_add"->{newExpense=true;"finance"}
        "focus_start"->{actions.startFocus();"focus"}
        else->externalRoute
      }
      if(destinations.any {it.route==destination}||destination in titles)navigate(destination)
      onRouteConsumed()
    }
  }
  Column(
    Modifier.fillMaxSize()
      .background(Bg)
      .then(if (fullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
      .imePadding()
  ) {
    if (!fullscreen && route != "tasks")
      Row(
        Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(CardRaised),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Outlined.AllInclusive, "Focusly", tint = Purple)
        }
        Column(Modifier.weight(1f)) {
          Text("FOCUSLY", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.1.sp)
          Text(
            titles[route] ?: destinations.find { it.route == route }?.label?.let { stringResource(it) } ?: "Home",
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-.5).sp,
          )
        }
        IconButton({ nav.navigate("settings") { launchSingleTop = true } }) {
          Icon(Icons.Outlined.NotificationsNone, "Alert settings", tint = TextMuted)
        }
        IconButton(
          { nav.navigate("settings") { launchSingleTop = true } },
          Modifier.size(40.dp).clip(CircleShape).background(Purple.copy(alpha = .16f)),
        ) {
          Icon(Icons.Outlined.PersonOutline, "Profile and settings", tint = Purple)
        }
      }
    Box(Modifier.weight(1f)) {
      NavHost(nav, startDestination = "home") {
        composable("home") { HomeScreen(::navigate) }
        composable("tasks") { TodoScreen(newTask, { newTask = false }) }
        composable("habits") { HabitsScreen(startNew=newHabit,onNewConsumed={newHabit=false}) }
        composable("focus") {
          FocusScreen(fullscreen = focusFullscreen, onFullscreenChange = { focusFullscreen = it })
        }
        composable("sounds") { SoundsScreen() }
        composable("settings") { SettingsScreen({ nav.popBackStack() }) }
        composable("notes") { NotesScreen({nav.popBackStack()},quickCreate=newNote,onQuickConsumed={newNote=false}) }
        composable("finance") {SecurityGate("finance",onBack={nav.popBackStack()}) {FinanceScreen(onBack={nav.popBackStack()},quickExpense=newExpense,onQuickConsumed={newExpense=false})} }
        composable("goals") {GoalsScreen({nav.popBackStack()})}
        composable("calendar") {PlannerScreen({nav.popBackStack()},::navigate,calendar=true)}
        composable("planner") {PlannerScreen({nav.popBackStack()},::navigate)}
        composable("bookmarks") {BookmarksScreen({nav.popBackStack()})}
        composable("detox") {DetoxScreen({nav.popBackStack()})}
        composable("focus-stats") {FocusStatsScreen({nav.popBackStack()},{nav.navigate("export")})}
        composable("reviews") {SecurityGate("finance",onBack={nav.popBackStack()}) {ReviewsScreen({nav.popBackStack()})}}
        composable("export") {ExportScreen({nav.popBackStack()},onBackup={nav.navigate("backup")})}
        composable("backup") {SecurityGate("backup",onBack={nav.popBackStack()}) {BackupScreen({nav.popBackStack()})}}
        composable("security") {SecuritySettingsScreen({nav.popBackStack()})}
        composable("widgets") {WidgetsScreen({nav.popBackStack()})}
      }
    }
    if (!keyboard && !fullscreen)
      Row(
        Modifier.fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 10.dp)
          .clip(RoundedCornerShape(32.dp))
          .background(Card)
          .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
      ) {
        destinations.forEach { destination ->
          val selected = route == destination.route
          Column(
            Modifier.weight(1f)
              .testTag("nav-${destination.route}")
              .clip(RoundedCornerShape(28.dp))
              .background(if (selected) CardRaised else Color.Transparent)
              .clickable { navigate(destination.route) }
              .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              destination.icon,
              "Open ${stringResource(destination.label)}",
              tint = if (selected) Purple else TextMuted,
              modifier = Modifier.size(22.dp),
            )
            Text(
              stringResource(destination.label),
              fontSize = 10.sp,
              color = if (selected) Purple else TextMuted,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
          }
        }
      }
  }
}
