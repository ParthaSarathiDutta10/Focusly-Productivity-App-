package com.focusly.app.core.designsystem

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable
fun AppCard(
  modifier: Modifier = Modifier,
  color: Color = Card,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(
    modifier.clip(RoundedCornerShape(22.dp)).background(color).padding(18.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
  )
}

@Composable
fun SectionLabel(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
  Row(
    Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    if (action != null) {
      if (onAction != null)
        TextButton(onClick = onAction) { Text(action, color = Purple, fontSize = 12.sp) }
      else Text(action, color = TextMuted, fontSize = 11.sp)
    }
  }
}

@Composable
fun PrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  color: Color = Purple,
  enabled: Boolean = true,
) {
  Button(
    onClick,
    modifier.fillMaxWidth().heightIn(min = 52.dp),
    enabled = enabled,
    shape = RoundedCornerShape(28.dp),
    colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color(0xFF23143A)),
  ) {
    Text(text, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
fun Pill(
  text: String,
  color: Color = Purple,
  selected: Boolean = false,
  onClick: (() -> Unit)? = null,
) {
  Box(
    Modifier.clip(RoundedCornerShape(24.dp))
      .background(if (selected) color else CardRaised)
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
      .padding(horizontal = 14.dp, vertical = 9.dp)
  ) {
    Text(text, color = if (selected) Color(0xFF25183A) else color, fontSize = 12.sp, maxLines = 1)
  }
}

@Composable
fun CircleIcon(
  icon: ImageVector,
  description: String,
  onClick: () -> Unit,
  tint: Color = Purple,
  background: Color = CardRaised,
  modifier: Modifier = Modifier,
) {
  IconButton(onClick, modifier.size(48.dp).clip(CircleShape).background(background)) {
    Icon(icon, description, tint = tint, modifier = Modifier.size(23.dp))
  }
}

@Composable
fun EmptyState(title: String, body: String, action: String, onAction: () -> Unit) {
  AppCard(Modifier.fillMaxWidth()) {
    Spacer(Modifier.height(14.dp))
    Text(title, style = MaterialTheme.typography.titleLarge)
    Text(body, color = TextMuted)
    PrimaryButton(action, onAction)
    Spacer(Modifier.height(8.dp))
  }
}

@Composable
fun ToggleRow(
  title: String,
  subtitle: String = "",
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f)) {
      Text(title, fontSize = 14.sp)
      if (subtitle.isNotEmpty()) Text(subtitle, fontSize = 11.sp, color = TextMuted)
    }
    Switch(checked, onCheckedChange)
  }
}
