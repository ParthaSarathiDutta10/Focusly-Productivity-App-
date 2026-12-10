package com.focusly.app.feature.insights

import com.focusly.app.core.database.FocusDay
import java.time.LocalDate

data class FocusStreaks(val current:Int,val longest:Int)
object InsightMath {
  /** A success is at least one completed WORK session. Current streak may end yesterday. */
  fun streaks(days:List<FocusDay>,today:LocalDate):FocusStreaks {
    val successes=days.filter {it.completed>0}.map {LocalDate.parse(it.date)}.filter {it<=today}.distinct().sorted()
    var longest=0;var run=0;var previous:LocalDate?=null
    successes.forEach {date->run=if(previous?.plusDays(1)==date)run+1 else 1;longest=maxOf(longest,run);previous=date}
    val successful=successes.toHashSet();var date=if(today in successful)today else today.minusDays(1);var current=0
    while(date in successful){current++;date=date.minusDays(1)}
    return FocusStreaks(current,longest)
  }
  fun change(current:Double,previous:Double):String = when {
    previous==0.0&&current==0.0 -> "No change"
    previous==0.0 -> "New this period"
    else -> String.format(java.util.Locale.US,"%+.1f%%",(current-previous)/previous*100)
  }
  /** Visible weighted score: completed tasks 40%, habit success 35%, focus target 25%. */
  fun dayScore(completedTasks:Int,habitRate:Double,focusMinutes:Long):Int =
    (40*(completedTasks/3.0).coerceIn(0.0,1.0)+35*habitRate.coerceIn(0.0,1.0)+25*(focusMinutes/90.0).coerceIn(0.0,1.0)).toInt()
}
