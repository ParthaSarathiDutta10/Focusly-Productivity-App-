package com.focusly.app.core.database

/** Small SQL projections, not independent persisted domain records. */
data class CompletedTaskDay(val date: String, val completed: Int)
data class GoalReviewSnapshot(val id: Long, val name: String, val goalType: String,
  val targetValue: String, val startValue: String, val endValue: String)
data class CalendarJournal(val id: Long, val date: String, val title: String?, val isLocked: Boolean)
