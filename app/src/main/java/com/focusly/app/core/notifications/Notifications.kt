package com.focusly.app.core.notifications

import android.app.*
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager

object Notifications {
  const val TASK = "task_alarms"
  const val TASK_RINGING = "task_alarm_controls"
  const val HABIT = "habit_reminders"
  const val FOCUS = "focus_timer"
  const val AUDIO = "sound_playback"
  const val GENERAL = "general"

  fun createChannels(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java)
    val previousTaskChannel = manager.getNotificationChannel(TASK)
    val task =
      NotificationChannel(TASK, "Task alarms", NotificationManager.IMPORTANCE_HIGH).apply {
        enableVibration(true)
        setSound(
          RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
          AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
      }
    // A separate channel is needed because Android retains an installed channel's sound settings.
    val ringing =
      NotificationChannel(
          TASK_RINGING,
          "Ringing task alarms",
          previousTaskChannel?.importance ?: NotificationManager.IMPORTANCE_HIGH,
        )
        .apply {
          previousTaskChannel?.vibrationPattern?.let { setVibrationPattern(it) }
          enableVibration(previousTaskChannel?.shouldVibrate() ?: true)
          setSound(null, null)
          lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
    manager.createNotificationChannels(
      listOf(
        task,
        ringing,
        NotificationChannel(HABIT, "Habit reminders", NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(FOCUS, "Focus timer", NotificationManager.IMPORTANCE_LOW),
        NotificationChannel(AUDIO, "Sound playback", NotificationManager.IMPORTANCE_LOW),
        NotificationChannel(GENERAL, "General", NotificationManager.IMPORTANCE_DEFAULT),
      )
    )
  }
}
