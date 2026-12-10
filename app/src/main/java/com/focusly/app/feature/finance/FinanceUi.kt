package com.focusly.app.feature.finance

import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.focusly.app.core.designsystem.*
import com.focusly.app.core.export.DocumentFiles

val FinanceGreen = Color(0xFF17BD98)
val FinanceTeal = Color(0xFF18BBCB)

fun financeIcon(name: String): ImageVector = when (name) {
  "restaurant" -> Icons.Outlined.Restaurant
  "directions_bus" -> Icons.Outlined.DirectionsBus
  "shopping_bag" -> Icons.Outlined.ShoppingBag
  "receipt" -> Icons.Outlined.ReceiptLong
  "school" -> Icons.Outlined.School
  "medical_services" -> Icons.Outlined.MedicalServices
  "home" -> Icons.Outlined.Home
  "movie" -> Icons.Outlined.Movie
  "subscriptions" -> Icons.Outlined.Subscriptions
  "flight" -> Icons.Outlined.Flight
  "work" -> Icons.Outlined.WorkOutline
  "laptop" -> Icons.Outlined.LaptopMac
  "storefront" -> Icons.Outlined.Storefront
  "card_giftcard" -> Icons.Outlined.CardGiftcard
  "shield" -> Icons.Outlined.Shield
  else -> Icons.Outlined.Savings
}

@Composable
fun FinanceFormDialog(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  var dialogView by remember { mutableStateOf<View?>(null) }
  Dialog(
    onDismissRequest = {
      val view = dialogView
      val ime = WindowInsetsCompat.Type.ime()
      if (view != null && ViewCompat.getRootWindowInsets(view)?.isVisible(ime) == true) {
        ViewCompat.getWindowInsetsController(view)?.hide(ime)
      } else {
        onClose()
      }
    },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    // The text field and its keyboard belong to this window, not the activity behind it.
    val view = LocalView.current
    DisposableEffect(view) {
      dialogView = view
      onDispose { dialogView = null }
    }
    Surface(Modifier.fillMaxWidth(.94f).widthIn(max = 560.dp).heightIn(max = 700.dp), shape = RoundedCornerShape(24.dp), color = Card) {
      Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(title, Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
          IconButton(onClose) { Icon(Icons.Outlined.Close, "Close") }
        }
        content()
      }
    }
  }
}

@Composable
fun FinanceField(label: String, value: String, onValue: (String) -> Unit, numeric: Boolean = false, singleLine: Boolean = true) {
  OutlinedTextField(value, onValue, Modifier.fillMaxWidth().testTag(label), label = { Text(label, fontSize = 12.sp) }, singleLine = singleLine,
    keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text), shape = RoundedCornerShape(12.dp))
}

@Composable
fun FinanceChoices(values: List<Pair<String, String>>, selected: String, onSelected: (String) -> Unit, color: Color = Purple) {
  LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    items(values, key = { it.first }) { (id, label) -> Pill(label, color, id == selected, { onSelected(id) }) }
  }
}

@Composable
fun FinanceColorPicker(value: Long, onValue: (Long) -> Unit) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    listOf(0xFF17BD98, 0xFF18BBCB, 0xFFAA81FF, 0xFFF5BE89, 0xFF9FC4FF, 0xFFFF6980).forEach { color ->
      IconButton({ onValue(color) }, Modifier.size(34.dp).clip(CircleShape).background(Color(color))) {
        if (value == color) Icon(Icons.Outlined.Check, "Selected color", tint = Bg, modifier = Modifier.size(20.dp))
      }
    }
  }
}

@Composable
fun FinanceError(message: String?) { if (message != null) Text(message, color = Rose, fontSize = 12.sp) }

@Composable
fun FinanceProgress(fraction: Float, color: Color = FinanceGreen) {
  LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(5.dp)), color = color, trackColor = CardRaised)
}

@Composable
fun FinanceBarChart(values: List<Pair<String, Long>>, color: Color = FinanceGreen) {
  val maximum = values.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
  Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
    Canvas(Modifier.fillMaxWidth().height(108.dp)) {
      if (values.isEmpty()) return@Canvas
      val segment = size.width / values.size
      values.forEachIndexed { index, (_, value) ->
        val height = FinanceMath.ratio(value, maximum) * (size.height - 3)
        drawRoundRect(color, Offset(segment * index + segment * .18f, size.height - height), Size(segment * .64f, height), androidx.compose.ui.geometry.CornerRadius(5f, 5f))
      }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
      values.forEach { (label, _) -> Text(label, color = TextMuted, fontSize = 10.sp, maxLines = 1) }
    }
  }
}

@Composable
fun FinanceLineChart(points: List<Float>, color: Color = Purple) {
  Canvas(Modifier.fillMaxWidth().height(128.dp)) {
    drawLine(CardRaised, Offset(0f, size.height), Offset(size.width, size.height), 2f)
    if (points.size == 1) drawCircle(color, 5f, Offset(size.width / 2f, size.height * (1 - points.first().coerceIn(0f, 1f))))
    points.zipWithNext().forEachIndexed { index, (first, second) ->
      val width = size.width / (points.size - 1)
      drawLine(color, Offset(index * width, size.height * (1 - first.coerceIn(0f, 1f))), Offset((index + 1) * width, size.height * (1 - second.coerceIn(0f, 1f))), 5f, StrokeCap.Round)
    }
  }
}

@Composable
fun FinanceDonut(values: List<Pair<Color, Long>>, total: Long) {
  Box(Modifier.size(134.dp), contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) {
      val inset = 11f
      val diameter = Size(size.width - inset * 2, size.height - inset * 2)
      if (total == 0L) drawArc(CardRaised, 0f, 360f, false, Offset(inset, inset), diameter, style = Stroke(18f))
      var start = -90f
      values.forEach { (color, amount) ->
        val sweep = FinanceMath.ratio(amount, total) * 360f
        drawArc(color, start, sweep, false, Offset(inset, inset), diameter, style = Stroke(18f, cap = StrokeCap.Butt))
        start += sweep
      }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text("TOTAL", fontSize = 9.sp, color = TextMuted)
      Text(FinanceMath.formatMoney(total), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
  }
}

@Composable
fun FinanceDeleteDialog(title: String, message: String, onClose: () -> Unit, onDelete: () -> Unit) {
  AlertDialog(onDismissRequest = onClose, containerColor = Card, title = { Text(title) }, text = { Text(message) },
    confirmButton = { TextButton(onDelete) { Text("Delete", color = Rose) } }, dismissButton = { TextButton(onClose) { Text("Cancel") } })
}

@Composable
fun FinanceExportDialog(result: FinanceExportResult, onClose: () -> Unit, onError: (String) -> Unit) {
  val context = LocalContext.current
  AlertDialog(onDismissRequest = onClose, containerColor = Card, title = { Text("Export ready") }, text = { Text("Your report was saved to the selected document.") },
    confirmButton = { TextButton(onClose) { Text("Done") } }, dismissButton = {
      Row {
        TextButton({ if (!DocumentFiles.open(context, result.uri, result.mimeType)) onError("No app can open this document") }) { Text("Open") }
        TextButton({ runCatching { DocumentFiles.share(context, result.uri, result.mimeType) }.onFailure { onError("Could not share this document") } }) { Text("Share") }
      }
    })
}
