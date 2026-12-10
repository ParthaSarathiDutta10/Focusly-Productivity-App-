package com.focusly.app.feature.insights

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.focusly.app.core.designsystem.Purple
import com.focusly.app.core.designsystem.TextMuted
import com.focusly.app.feature.life.DataBars
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun DailyFocusLine(days: List<Pair<LocalDate, Long>>, color: Color) {
  val peak = days.maxByOrNull { it.second }
  if (peak == null || peak.second <= 0L) {
    Text("There are no recorded focus minutes in this period yet.", color = TextMuted, fontSize = 12.sp)
    return
  }
  val axisMax = Math.ceil(peak.second / 60000.0).toLong().coerceAtLeast(1L)
  val format = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
  val description = days.joinToString(". ") { (date, millis) -> "${date.format(format)}, ${millis / 60000} minutes" }
  Text("$axisMax min", color = TextMuted, fontSize = 11.sp)
  Canvas(Modifier.fillMaxWidth().height(104.dp).padding(horizontal = 4.dp, vertical = 4.dp)
    .semantics { contentDescription = description }) {
    val baseline = size.height
    val gridColor = TextMuted.copy(alpha = .28f)
    for (level in 0..2) {
      val y = baseline * level / 2f
      drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    }
    var last: Offset? = null
    days.forEachIndexed { index, (_, millis) ->
      val x = if (days.size == 1) size.width / 2 else size.width * index / days.lastIndex
      val y = baseline * (1f - (millis / (axisMax * 60000.0)).toFloat())
      val position = Offset(x, y)
      last?.let { drawLine(color, it, position, 2.dp.toPx()) }
      drawCircle(color, 2.5.dp.toPx(), position)
      last = position
    }
  }
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text("0 min · ${days.first().first.format(format)}", color = TextMuted, fontSize = 11.sp)
    if (days.size > 1) Text(days.last().first.format(format), color = TextMuted, fontSize = 11.sp)
  }
  Text("Each point shows recorded focus time for one day. Your highest daily total was on ${peak.first.format(format)}. Points on the baseline mark days with no recorded focus time.",
    color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
}

/** Tick labels use the same evenly spaced positions as the chart bars. */
@Composable internal fun InsightBars(points: List<FocusChartPoint>, color: Color = Purple) {
  DataBars(points.map { it.millis / 60000f }, emptyList(), color)
  Row(Modifier.fillMaxWidth()) {
    val step = maxOf(1, points.size / 7)
    points.forEachIndexed { index, point ->
      Text(if (index % step == 0 || index == points.lastIndex) point.label else "", Modifier.weight(1f),
        fontSize = 8.sp, color = TextMuted, textAlign = TextAlign.Center, maxLines = 1)
    }
  }
}
