package com.focusly.app

import com.focusly.app.core.alarms.AlarmScheduler
import com.focusly.app.core.audio.AudioEngine
import com.focusly.app.core.database.FocuslyDatabase
import com.focusly.app.data.repository.LocalRepository
import com.focusly.app.domain.repository.AppRepository
import com.focusly.app.feature.focus.FocusController
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Debug-only access to real app dependencies for device acceptance tests. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface TestDependencies {
  fun db(): FocuslyDatabase

  fun repo(): AppRepository

  fun local(): LocalRepository

  fun audio(): AudioEngine

  fun focus(): FocusController
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AlarmTestDependencies {
  fun alarms(): AlarmScheduler
}
