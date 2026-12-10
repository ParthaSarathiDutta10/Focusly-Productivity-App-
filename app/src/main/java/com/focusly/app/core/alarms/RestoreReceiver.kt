package com.focusly.app.core.alarms

import android.content.*
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.*

@AndroidEntryPoint
class RestoreReceiver : BroadcastReceiver() {
  @Inject lateinit var scheduler: AlarmScheduler
  @Inject lateinit var focus: com.focusly.app.feature.focus.FocusController

  override fun onReceive(context: Context, intent: Intent) {
    if (
      intent.action !in
        setOf(
          Intent.ACTION_BOOT_COMPLETED,
          Intent.ACTION_TIME_CHANGED,
          Intent.ACTION_TIMEZONE_CHANGED,
          Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    )
      return
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        scheduler.restoreAll()
        focus.restoreScheduling(false)
      } finally {
        pending.finish()
      }
    }
  }
}
