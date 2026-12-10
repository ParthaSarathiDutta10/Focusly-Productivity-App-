package com.focusly.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusly.app.core.database.*
import com.focusly.app.data.repository.LocalRepository
import com.focusly.app.domain.repository.AppRepository
import com.focusly.app.feature.habits.HabitCalculations
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.*
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class HomePulse(val tasks:TaskPulse=TaskPulse(),val habits:Int=0,val completedHabits:Int=0,val focusMinutes:Long=0)
@HiltViewModel
class HomeViewModel @Inject constructor(
  private val repo:AppRepository, local:LocalRepository, db:FocuslyDatabase,
  private val controller:com.focusly.app.feature.focus.FocusController,
  private val audio:com.focusly.app.core.audio.AudioEngine,
  security:com.focusly.app.core.security.SecurityController,
):ViewModel() {
  val securityState=security.state
  val today=MutableStateFlow(LocalDate.now())
  private val dao=db.dao()
  val pulse=today.flatMapLatest { date ->
    val start=date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val end=date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    combine(dao.taskPulse(start,end),dao.habits(),dao.entriesBetween(date.toString(),date.toString()),dao.focusPulse(start,end)) { tasks, habits, entries, focus ->
      val active=habits.filter { !it.archived && HabitCalculations.eligible(it,date) };val byId=entries.associateBy { it.habitId }
      HomePulse(tasks,active.size,active.count { HabitCalculations.successful(it,byId[it.id]) },focus.millis/60000)
    }
  }.flowOn(Dispatchers.Default).stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),HomePulse())
  val tools=dao.toolPulse().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),ToolPulse())
  val planner=today.flatMapLatest { db.lifeDao().plannerEntries(it.toString(),it.toString()) }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
  val due=today.flatMapLatest {
    dao.scheduledTasksBetween(it.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),it.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),10)
  }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
  val spending=today.flatMapLatest { db.financeDao().totals(it.withDayOfMonth(1).toString(),it.withDayOfMonth(it.lengthOfMonth()).toString()) }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),FinancePeriodTotals())
  val focus=controller.snapshot;val focusNow=controller.now;val focusSettings=controller.settings;val audioState=audio.state
  val mixes=repo.mixes.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
  init { viewModelScope.launch { local.ensureLists() } }
  fun refreshDate() { today.value=LocalDate.now() }
  fun refreshFocusScheduling() { viewModelScope.launch { controller.restoreScheduling() } }
  fun startFocus() { viewModelScope.launch { controller.resume() } }
  fun playMix() { viewModelScope.launch {
    if(audio.state.value.tracks.isNotEmpty()) audio.resumeAll()
    else { val mix=repo.mixes.first().firstOrNull(); val tracks=if(mix!=null) repo.mixTracks.first().filter { it.mixId==mix.id }.associate { it.soundId to it.volume } else com.focusly.app.core.audio.SoundJourneys.first().tracks;audio.loadMix(tracks) }
  } }
}
