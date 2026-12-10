package com.focusly.app

import android.app.Application
import com.focusly.app.core.notifications.Notifications
import dagger.hilt.android.HiltAndroidApp
import com.focusly.app.data.repository.LifeRepository
import com.focusly.app.feature.finance.FinanceSchedules
import javax.inject.Inject
import kotlinx.coroutines.*

@HiltAndroidApp
class FocuslyApplication : Application() {
  @Inject lateinit var life: LifeRepository
  override fun onCreate() {
    super.onCreate()
    Notifications.createChannels(this)
    FinanceSchedules.schedule(this)
    com.focusly.app.feature.widgets.WidgetUpdates.start(this)
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { life.ensureDefaults() }
  }
}
