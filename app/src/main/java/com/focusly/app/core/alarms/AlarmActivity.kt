package com.focusly.app.core.alarms

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.focusly.app.core.database.TaskEntity
import com.focusly.app.core.designsystem.*
import com.focusly.app.domain.repository.AppRepository
import dagger.hilt.android.AndroidEntryPoint
import java.time.*
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@AndroidEntryPoint
class AlarmActivity : ComponentActivity() {
  @Inject lateinit var repo: AppRepository

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setShowWhenLocked(true)
    setTurnScreenOn(true)
    val id = intent.getLongExtra("id", 0)
    val ringing = intent.getLongExtra("ring_time", System.currentTimeMillis())
    setContent {
      var task by remember { mutableStateOf<TaskEntity?>(null) }
      LaunchedEffect(id) { task = repo.getTask(id) }
      FocuslyTheme {
        Surface(color = Bg) {
          val date = Instant.ofEpochMilli(ringing).atZone(ZoneId.systemDefault())
          Column(
            Modifier.fillMaxSize()
              .verticalScroll(rememberScrollState())
              .padding(24.dp)
              .statusBarsPadding()
              .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
          ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(
                "SYSTEM PROTOCOL ACTIVE",
                fontSize = 11.sp,
                letterSpacing = 1.sp,
                color = TextMuted,
              )
              Icon(Icons.Outlined.NotificationsActive, "Alarm ringing", tint = Rose)
            }
            Spacer(Modifier.height(20.dp))
            Pill("● TASK ALARM · RINGING", Rose)
            Text("Scheduled task reminder", fontSize = 12.sp, color = TextMuted)
            Text(
              date.format(DateTimeFormatter.ofPattern("hh:mm")),
              fontSize = 72.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              date.format(DateTimeFormatter.ofPattern("a · EEEE, MMMM d")),
              fontSize = 16.sp,
              color = Purple,
            )
            AppCard(Modifier.fillMaxWidth()) {
              Pill("FOCUS & FOLLOW THROUGH", Blue)
              Text(
                task?.title ?: "Task alarm",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
              )
              if (!task?.notes.isNullOrBlank()) Text(task!!.notes, color = TextMuted)
            }
            Icon(Icons.Outlined.GraphicEq, null, tint = Purple, modifier = Modifier.size(64.dp))
            Text("Take a breath. Your next step is ready.", color = TextMuted, fontSize = 12.sp)
            var drag by remember { mutableFloatStateOf(0f) }
            Row(
              Modifier.fillMaxWidth()
                .height(70.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(CardRaised)
                .pointerInput(id) {
                  detectHorizontalDragGestures(
                    onHorizontalDrag = { _, amount ->
                      drag += amount
                      if (drag > 140) act("dismiss", id)
                    },
                    onDragEnd = { drag = 0f },
                  )
                }
                .clickable { act("dismiss", id) }
                .padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Outlined.NotificationsOff,
                "Dismiss task alarm",
                tint = Purple,
                modifier = Modifier.size(40.dp),
              )
              Text(
                "SLIDE TO DISMISS  »",
                Modifier.weight(1f),
                fontWeight = FontWeight.Medium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              if ((task?.snoozeMinutes ?: 5) > 0)
                Button(
                  { act("snooze", id) },
                  Modifier.weight(1f).height(54.dp),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = CardRaised,
                      contentColor = TextPrimary,
                    ),
                ) {
                  Text("Snooze (${task?.snoozeMinutes?:5}m)", fontSize = 12.sp)
                }
              Button(
                { act("complete", id) },
                Modifier.weight(1f).height(54.dp),
                colors =
                  ButtonDefaults.buttonColors(containerColor = Color(0xFF13BB91), contentColor = Bg),
              ) {
                Text("Mark as Done", fontSize = 12.sp)
              }
            }
          }
        }
      }
    }
  }

  private fun act(action: String, id: Long) {
    sendBroadcast(
      Intent(this, AlarmReceiver::class.java).setAction("com.focusly.$action").putExtra("id", id)
    )
    finish()
  }
}
