package com.focusly.app.feature.insights

import com.focusly.app.core.database.FocusDay
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class InsightMathTest {
  private val today=LocalDate.of(2026,10,8)
  @Test fun interruptedOnlyDaysDoNotExtendStreak() {
    val result=InsightMath.streaks(listOf(FocusDay("2026-10-06",10,1),FocusDay("2026-10-07",10,0),FocusDay("2026-10-08",10,1)),today)
    assertEquals(1,result.current);assertEquals(1,result.longest)
  }
  @Test fun currentMayEndYesterdayAndLongestSurvivesGap() {
    val result=InsightMath.streaks(listOf(FocusDay("2026-10-04",10,1),FocusDay("2026-10-05",10,1),FocusDay("2026-10-06",10,1),FocusDay("2026-10-07",10,1)),today)
    assertEquals(FocusStreaks(4,4),result)
  }
  @Test fun duplicatesAndFutureDaysDoNotInflateStreak() {
    val result=InsightMath.streaks(listOf(FocusDay("2026-10-08",10,1),FocusDay("2026-10-08",20,1),FocusDay("2026-10-09",20,1)),today)
    assertEquals(FocusStreaks(1,1),result)
  }
  @Test fun noPercentageIsInventedForZeroBaseline() {
    assertEquals("New this period",InsightMath.change(10.0,0.0));assertEquals("No change",InsightMath.change(0.0,0.0));assertEquals("-50.0%",InsightMath.change(5.0,10.0))
  }
  @Test fun oldSuccessfulDaysDoNotMakeCurrentStreak() {
    assertEquals(0,InsightMath.streaks(listOf(FocusDay("2026-10-01",10,1)),today).current)
  }
}
