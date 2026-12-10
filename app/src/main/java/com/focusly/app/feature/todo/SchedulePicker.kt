@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.focusly.app.feature.todo

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.focusly.app.core.designsystem.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
fun SchedulePicker(
  current: Long?,
  dismiss: () -> Unit,
  modifier: Modifier = Modifier,
  save: (Long?) -> Unit,
) {
  val initial =
    remember(current) {
      Instant.ofEpochMilli(current ?: System.currentTimeMillis() + 3600000)
        .atZone(ZoneId.systemDefault())
    }
  var tab by remember { mutableIntStateOf(0) }
  var keyboard by remember { mutableStateOf(false) }
  var selectedDate by remember { mutableStateOf(initial.toLocalDate()) }
  val context = LocalContext.current
  val time =
    rememberTimePickerState(
      initialHour = initial.hour,
      initialMinute = initial.minute,
      is24Hour = DateFormat.is24HourFormat(context),
    )
  val maxHeight = (LocalConfiguration.current.screenHeightDp - 32).coerceAtLeast(240).dp

  Dialog(dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Surface(
      modifier
        .padding(horizontal = 16.dp)
        .widthIn(max = 560.dp)
        .fillMaxWidth()
        .heightIn(max = maxHeight)
        .testTag("schedule-dialog"),
      shape = RoundedCornerShape(28.dp),
      color = MaterialTheme.colorScheme.surface,
    ) {
      Column(Modifier.padding(vertical = 16.dp)) {
        Row(
          Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Pill("Clock", Blue, tab == 0, { tab = 0 })
          Pill("Calendar", Blue, tab == 1, { tab = 1 })
        }
        // Only the picker body scrolls, so its actions stay reachable on short screens.
        Column(
          Modifier.weight(1f, fill = false)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (tab == 0) {
            if (keyboard) TimeInput(time)
            else TimePicker(time, layoutType = TimePickerLayoutType.Vertical)
            TextButton({ keyboard = !keyboard }) {
              Icon(Icons.Outlined.Keyboard, null)
              Text(if (keyboard) "Use clock" else "Enter time")
            }
          } else {
            ScheduleCalendar(selectedDate, { selectedDate = it })
          }
          TextButton({ save(null) }) { Text("No time", color = TextMuted) }
        }
        FlowRow(
          Modifier.fillMaxWidth().padding(horizontal = 12.dp),
          horizontalArrangement = Arrangement.End,
        ) {
          TextButton(dismiss) { Text("Cancel") }
          TextButton({
            save(
              selectedDate
                .atTime(time.hour, time.minute)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
            )
          }) {
            Text("Set schedule", color = Blue)
          }
        }
      }
    }
  }
}

/** Weighted columns avoid the fixed minimum width of Material's embedded DatePicker. */
@Composable
private fun ScheduleCalendar(selected: LocalDate, onSelect: (LocalDate) -> Unit) {
  val locale = Locale.getDefault()
  val today = LocalDate.now()
  var month by remember { mutableStateOf(YearMonth.from(selected)) }
  var choosingYear by remember { mutableStateOf(false) }
  val firstWeekday = WeekFields.of(locale).firstDayOfWeek
  val weekdays = (0..6).map { firstWeekday.plus(it.toLong()) }
  val first = month.atDay(1)
  val offset = (first.dayOfWeek.value - firstWeekday.value + 7) % 7
  val rows = (offset + month.lengthOfMonth() + 6) / 7

  Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
    Text("Select date", Modifier.padding(horizontal = 4.dp), color = TextMuted, fontSize = 13.sp)
    Text(
      selected.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)),
      Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
      color = TextPrimary,
      fontSize = 26.sp,
    )
    HorizontalDivider()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      TextButton(
        { choosingYear = !choosingYear },
        Modifier.weight(1f).testTag("schedule-month-year"),
      ) {
        Text(
          month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
          color = TextPrimary,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.weight(1f),
        )
        Icon(
          if (choosingYear) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
          "Choose year",
        )
      }
      if (!choosingYear) {
        IconButton(
          { month = month.minusMonths(1) },
          Modifier.size(40.dp),
          enabled = month > YearMonth.of(1900, 1),
        ) {
          Icon(Icons.Outlined.ChevronLeft, "Previous month")
        }
        IconButton(
          { month = month.plusMonths(1) },
          Modifier.size(40.dp),
          enabled = month < YearMonth.of(2100, 12),
        ) {
          Icon(Icons.Outlined.ChevronRight, "Next month")
        }
      }
    }
    if (choosingYear) {
      val years = (1900..2100).toList().chunked(3)
      LazyColumn(
        Modifier.fillMaxWidth().height(240.dp),
        state = rememberLazyListState(initialFirstVisibleItemIndex = (month.year - 1900) / 3),
      ) {
        items(years) { row ->
          Row(Modifier.fillMaxWidth()) {
            row.forEach { year ->
              TextButton(
                {
                  month = month.withYear(year)
                  choosingYear = false
                },
                Modifier.weight(1f),
              ) {
                Text(year.toString(), color = if (month.year == year) Purple else TextPrimary)
              }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
          }
        }
      }
    } else {
      Row(Modifier.fillMaxWidth().testTag("schedule-weekdays")) {
        weekdays.forEach { weekday ->
          Box(
            Modifier.weight(1f).heightIn(min = 40.dp).testTag("schedule-weekday-${weekday.value}"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              weekday.getDisplayName(TextStyle.NARROW, locale),
              color = TextMuted,
              fontSize = 13.sp,
            )
          }
        }
      }
      repeat(rows) { row ->
        Row(Modifier.fillMaxWidth().testTag("schedule-week-$row")) {
          repeat(7) { column ->
            val day = row * 7 + column - offset + 1
            if (day !in 1..month.lengthOfMonth()) {
              Spacer(Modifier.weight(1f).height(48.dp))
            } else {
              val date = month.atDay(day)
              Box(
                Modifier.weight(1f)
                  .height(48.dp)
                  .testTag("schedule-day-$date")
                  .semantics {
                    contentDescription =
                      date.format(
                        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
                      )
                  }
                  .selectable(selected == date, role = Role.Button, onClick = { onSelect(date) }),
                contentAlignment = Alignment.Center,
              ) {
                Box(
                  Modifier.size(38.dp)
                    .then(
                      if (selected == date) Modifier.background(Purple, CircleShape)
                      else if (date == today) Modifier.border(1.dp, Purple, CircleShape)
                      else Modifier
                    ),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    day.toString(),
                    fontSize = 14.sp,
                    color = if (selected == date) Bg else TextPrimary,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
