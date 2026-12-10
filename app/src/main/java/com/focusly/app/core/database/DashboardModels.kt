package com.focusly.app.core.database

data class TaskPulse(val total: Int=0, val active: Int=0, val doneToday: Int=0, val dueToday: Int=0)
data class FocusPulse(val millis: Long=0, val completed: Int=0)
data class ToolPulse(val notes: Int=0, val journals: Int=0, val bookmarks: Int=0, val unread: Int=0, val goals: Int=0)
data class FocusSummary(val millis:Long=0,val completed:Int=0,val interrupted:Int=0,val completedMillis:Long=0)
data class FocusDay(val date:String,val millis:Long,val completed:Int)
data class ReviewTaskCounts(val created:Int=0,val completed:Int=0)
