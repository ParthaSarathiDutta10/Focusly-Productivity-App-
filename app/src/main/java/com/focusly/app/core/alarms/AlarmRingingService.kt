package com.focusly.app.core.alarms

import android.app.*
import android.content.*
import android.media.*
import android.net.Uri
import android.os.*
import androidx.core.app.NotificationCompat
import com.focusly.app.R
import com.focusly.app.core.database.TaskEntity
import com.focusly.app.core.notifications.Notifications

class AlarmRingingService : Service() {
  private var player: MediaPlayer? = null
  private var lock: PowerManager.WakeLock? = null
  private var activeAlarm: Pair<Long, Long>? = null
  private val handler = Handler(Looper.getMainLooper())

  override fun onBind(intent: Intent?) = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val id = intent?.getLongExtra("id", 0) ?: 0
    if (id == 0L) {
      stopSelf()
      return START_NOT_STICKY
    }
    val task =
      TaskEntity(
        id = id,
        title = intent!!.getStringExtra("title") ?: "Task alarm",
        notes = intent.getStringExtra("notes") ?: "",
        fullscreen = intent.getBooleanExtra("fullscreen", false),
        snoozeMinutes = intent.getIntExtra("snooze", 5),
        toneUri = intent.getStringExtra("tone") ?: "",
        scheduledAt = intent.getLongExtra("ring_time", System.currentTimeMillis()),
      )
    val occurrence = id to intent.getLongExtra("trigger", task.scheduledAt!!)
    if (activeAlarm == occurrence) return START_NOT_STICKY
    activeAlarm = occurrence
    startForeground(NOTIFICATION_ID, notification(this, task))
    releasePlayback()
    lock =
      (getSystemService(POWER_SERVICE) as PowerManager)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "focusly:task-alarm")
        .apply { acquire(180000) }
    val defaultTone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
    val selectedTone = if (task.toneUri.isBlank()) defaultTone else Uri.parse(task.toneUri)
    player = createPlayer(selectedTone)
    if (player == null && selectedTone != defaultTone) player = createPlayer(defaultTone)
    // If playback cannot start, the notification is the sole audible fallback.
    if (player == null) postFallback(this, task)
    handler.removeCallbacksAndMessages(null)
    handler.postDelayed({ stopSelf() }, 180000)
    return START_NOT_STICKY
  }

  private fun createPlayer(tone: Uri): MediaPlayer? {
    val candidate = runCatching { MediaPlayer() }.getOrNull() ?: return null
    return runCatching {
        candidate.apply {
          setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_ALARM)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          setDataSource(this@AlarmRingingService, tone)
          isLooping = true
          prepare()
          start()
        }
      }
      .onFailure { candidate.release() }
      .getOrNull()
  }

  private fun releasePlayback() {
    player?.release()
    player = null
    if (lock?.isHeld == true) lock?.release()
    lock = null
  }

  override fun onDestroy() {
    handler.removeCallbacksAndMessages(null)
    releasePlayback()
    activeAlarm = null
    getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    super.onDestroy()
  }

  companion object {
    const val NOTIFICATION_ID = 7001

    fun notification(
      context: Context,
      task: TaskEntity,
      serviceOwnsAudio: Boolean = true,
    ): Notification {
      val open =
        PendingIntent.getActivity(
          context,
          task.id.toInt(),
          Intent(context, AlarmActivity::class.java)
            .putExtra("id", task.id)
            .putExtra("ring_time", task.scheduledAt)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      val manager = context.getSystemService(NotificationManager::class.java)
      val channel = if (serviceOwnsAudio) Notifications.TASK_RINGING else Notifications.TASK
      return NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_focusly)
        .setContentTitle(task.title)
        .setContentText(task.notes.ifBlank { "Scheduled task alarm" })
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setOngoing(true)
        // Keep heads-up alerts on the soundless channel; suppress any user-added channel tone.
        .setSilent(serviceOwnsAudio && manager.getNotificationChannel(channel)?.sound != null)
        .setOnlyAlertOnce(serviceOwnsAudio)
        .setContentIntent(open)
        .addAction(
          0,
          "Dismiss",
          AlarmReceiver.actionIntent(context, "com.focusly.dismiss", task.id),
        )
        .apply {
          if (task.snoozeMinutes > 0)
            addAction(
              0,
              "Snooze",
              AlarmReceiver.actionIntent(context, "com.focusly.snooze", task.id),
            )
          addAction(0, "Done", AlarmReceiver.actionIntent(context, "com.focusly.complete", task.id))
          if (task.fullscreen && (Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()))
            setFullScreenIntent(open, true)
        }
        .build()
    }

    fun postFallback(context: Context, task: TaskEntity) {
      context
        .getSystemService(NotificationManager::class.java)
        .notify(NOTIFICATION_ID, notification(context, task, serviceOwnsAudio = false))
    }
  }
}
