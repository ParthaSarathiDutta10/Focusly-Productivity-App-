package com.focusly.app.core.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.*

@AndroidEntryPoint
class SleepTimerReceiver : BroadcastReceiver() {
  @Inject lateinit var audio: AudioEngine
  override fun onReceive(context: Context, intent: Intent) {
    val deadline = intent.getLongExtra("deadline", 0)
    if (deadline <= 0) return
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
      try { audio.awaitReady(); audio.expireSleepTimer(deadline) } finally { pending.finish() }
    }
  }
}
