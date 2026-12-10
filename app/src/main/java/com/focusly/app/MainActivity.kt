package com.focusly.app

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import com.focusly.app.core.designsystem.*
import com.focusly.app.core.navigation.FocuslyApp
import dagger.hilt.android.AndroidEntryPoint
import com.focusly.app.core.security.SecurityController
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
  @Inject lateinit var security: SecurityController
  private val pendingNavigation = MutableStateFlow<String?>(null)
  val navigationRequests = pendingNavigation.asStateFlow()
  private var externalRoute by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    readNavigation(intent)
    setContent { FocuslyTheme { Surface(color = Bg) { FocuslyApp(externalRoute,::clearNavigationRequest) } } }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    readNavigation(intent)
  }

  private fun readNavigation(intent: Intent) {
    val route = intent.getStringExtra("route") ?: intent.getStringExtra("destination")
      ?: intent.getStringExtra("action")
    pendingNavigation.value = route
    externalRoute = route
  }

  fun clearNavigationRequest() {
    pendingNavigation.value = null
    externalRoute = null
  }

  override fun onStart() {
    super.onStart()
    security.foreground()
  }

  override fun onStop() {
    security.background()
    super.onStop()
  }
}
