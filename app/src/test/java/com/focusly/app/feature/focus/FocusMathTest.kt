package com.focusly.app.feature.focus

import org.junit.Assert.*
import org.junit.Test

class FocusMathTest {
  @Test
  fun backgroundTimeUsesDeadline() {
    val running = FocusMath.start(FocusSnapshot(), 1000)
    assertEquals(1200000L, FocusMath.remaining(running, 301000))
    assertEquals(0L, FocusMath.remaining(running, 2000000))
  }

  @Test
  fun pauseAndResumeDoNotCountPausedTime() {
    val start = FocusMath.start(FocusSnapshot(), 1000)
    val pause = FocusMath.pause(start, 61000)
    assertEquals(1440000L, FocusMath.remaining(pause, 9000000))
    val resume = FocusMath.start(pause, 600000)
    assertEquals(1430000L, FocusMath.remaining(resume, 610000))
    assertEquals(70000L, FocusMath.activeDuration(resume, 610000))
  }

  @Test
  fun fourthWorkLeadsToLongBreak() {
    var s = FocusSnapshot()
    repeat(3) {
      s = FocusMath.advance(s, FocusSettings(), true)
      assertEquals(FocusPhase.SHORT_BREAK, s.phase)
      s = FocusMath.advance(s, FocusSettings(), true)
    }
    s = FocusMath.advance(s, FocusSettings(), true)
    assertEquals(FocusPhase.LONG_BREAK, s.phase)
    assertEquals(4, s.sessionNumber)
    assertEquals(900000L, s.pausedRemaining)
  }

  @Test
  fun interruptedSessionCanSkipWithoutClaimingCompletion() {
    val next = FocusMath.advance(FocusSnapshot(), FocusSettings(), false)
    assertEquals(FocusStatus.IDLE, next.status)
    assertEquals(FocusPhase.SHORT_BREAK, next.phase)
  }

  @Test
  fun invalidDurationsAreClamped() {
    val settings =
      FocusSettings(workMinutes = 0, longBreakEvery = 0, ambientVolume = 3f).validated()
    assertEquals(1, settings.workMinutes)
    assertEquals(1, settings.longBreakEvery)
    assertEquals(1f, settings.ambientVolume)
  }

  @Test
  fun secondRoundIncrementsAfterBreak() {
    val b = FocusMath.advance(FocusSnapshot(), FocusSettings(), false)
    val work = FocusMath.advance(b, FocusSettings(), false)
    assertEquals(2, work.sessionNumber)
    assertEquals(FocusPhase.WORK, work.phase)
  }

  @Test
  fun timeLabelRoundsUpAtPartialSecond() {
    assertEquals("25:00", FocusMath.timeLabel(1499999))
    assertEquals("00:00", FocusMath.timeLabel(-1))
  }
}
