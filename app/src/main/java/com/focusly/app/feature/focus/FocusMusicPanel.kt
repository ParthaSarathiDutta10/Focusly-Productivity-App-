package com.focusly.app.feature.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusly.app.core.audio.SoundCategory
import com.focusly.app.core.designsystem.*

@Composable
internal fun FocusMusicPanel(state: FocusUiState, viewModel: FocusViewModel, onBack: () -> Unit) {
  var selected by
    remember(state.settings.soundId) { mutableStateOf(findFocusSound(state.settings.soundId).id) }
  var ambient by remember { mutableStateOf(state.settings.ambientVolume) }
  var effect by remember { mutableStateOf(state.settings.effectVolume) }
  var preview by remember { mutableStateOf<String?>(null) }
  var category by remember { mutableStateOf<SoundCategory?>(null) }
  val sounds =
    remember(category) { FocusSounds.filter { category == null || it.spec?.category == category } }
  val selectedSound = findFocusSound(selected)
  val pages = sounds.chunked(4)
  val pager = rememberPagerState(pageCount = { pages.size })
  LaunchedEffect(category) { pager.scrollToPage(0) }
  DisposableEffect(Unit) { onDispose { viewModel.stopPreview() } }
  LazyColumn(
    Modifier.fillMaxSize().testTag("focus-music").padding(horizontal = 18.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      FocusPanelHeader("Focus Sounds", "Curated local soundscapes for uninterrupted flow", onBack)
    }
    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Pill("All", Purple, selected = category == null, onClick = { category = null }) }
        items(SoundCategory.entries) { soundCategory ->
          Pill(
            soundCategory.title,
            Purple,
            selected = category == soundCategory,
            onClick = { category = soundCategory },
          )
        }
      }
    }
    item {
      AppCard(color = CardRaised) {
        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FocusSoundIcon(selectedSound, Modifier.size(32.dp), Purple)
          Column(Modifier.weight(1f)) {
            Text(
              selectedSound.title,
              color = TextPrimary,
              fontSize = 18.sp,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              if (selected == state.settings.soundId) "ACTIVE" else "READY TO APPLY",
              color = Purple,
              fontSize = 10.sp,
            )
          }
        }
        VolumeControl("Ambient Sound Volume", ambient, Purple) { ambient = it }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.weight(1f)) {
            VolumeControl("Session Alarm Volume", effect, Peach) { effect = it }
          }
          CircleIcon(
            Icons.Outlined.PlayArrow,
            "Preview session alarm",
            { viewModel.previewChime(effect) },
            tint = Peach,
          )
        }
      }
    }
    item {
      SectionLabel(
        category?.title?.uppercase() ?: "SOUNDSCAPES LIBRARY",
        "${sounds.count { it.id != "none" }} sounds${if (category == null) " + Silence" else ""}",
      )
      HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxWidth().height(418.dp),
        pageSpacing = 12.dp,
      ) { index ->
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          pages[index].chunked(2).forEach { row ->
            Row(
              Modifier.fillMaxWidth().weight(1f),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              row.forEach { sound ->
                FocusSoundCard(
                  sound,
                  selected == sound.id,
                  preview == sound.id,
                  Modifier.weight(1f).fillMaxSize(),
                  onSelect = { selected = sound.id },
                  onPreview = {
                    if (preview == sound.id || sound.id == "none") {
                      viewModel.stopPreview()
                      preview = null
                    } else {
                      preview = sound.id
                      viewModel.preview(sound, ambient)
                    }
                  },
                )
              }
              if (row.size == 1) Spacer(Modifier.weight(1f))
            }
          }
          if (pages[index].size <= 2) Spacer(Modifier.weight(1f))
        }
      }
      Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
      ) {
        pages.indices.forEach { index ->
          Box(
            Modifier.size(if (index == pager.currentPage) 9.dp else 6.dp)
              .clip(CircleShape)
              .background(if (index == pager.currentPage) Purple else CardRaised)
          )
        }
      }
      Text(
        "Swipe to browse · tap the play button to preview",
        color = TextMuted,
        fontSize = 11.sp,
        modifier = Modifier.padding(top = 10.dp),
      )
    }
    item {
      if (preview != null)
        Text(
          "Live preview: ${preview?.let { findFocusSound(it).title }}",
          color = Purple,
          fontSize = 12.sp,
        )
      PrimaryButton(
        "Apply to Session",
        {
          viewModel.saveSound(selected, ambient, effect)
          onBack()
        },
        Modifier.fillMaxWidth(),
      )
      Text(
        "Your sound collection, available offline.",
        color = TextMuted,
        fontSize = 11.sp,
        modifier = Modifier.padding(top = 12.dp),
      )
    }
    item { Spacer(Modifier.height(12.dp)) }
  }
}

@Composable
private fun FocusSoundCard(
  sound: FocusSound,
  selected: Boolean,
  previewing: Boolean,
  modifier: Modifier,
  onSelect: () -> Unit,
  onPreview: () -> Unit,
) {
  Column(
    modifier
      .clip(RoundedCornerShape(16.dp))
      .background(if (selected) CardRaised else Card)
      .border(
        if (selected) 2.dp else 0.dp,
        if (selected) Purple else Color.Transparent,
        RoundedCornerShape(16.dp),
      )
      .clickable(onClick = onSelect)
      .padding(13.dp),
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        Modifier.size(56.dp)
          .clip(RoundedCornerShape(17.dp))
          .background(
            Brush.radialGradient(listOf(Purple.copy(alpha = .7f), Purple.copy(alpha = .16f)))
          ),
        contentAlignment = Alignment.Center,
      ) {
        FocusSoundIcon(sound, Modifier.size(31.dp), TextPrimary)
      }
      CircleIcon(
        if (sound.id == "none") Icons.Outlined.VolumeOff
        else if (previewing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
        if (sound.id == "none") "Stop sound preview" else "Preview ${sound.title}",
        onPreview,
        tint = TextMuted,
        modifier = Modifier.size(34.dp),
      )
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Text(
        sound.title,
        color = if (selected) Purple else TextPrimary,
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Text(sound.description, color = TextMuted, fontSize = 11.sp, maxLines = 2)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (selected)
          Icon(Icons.Outlined.Check, null, tint = Purple, modifier = Modifier.size(14.dp))
        Text(if (selected) "Selected" else "Available offline", color = Purple, fontSize = 10.sp)
      }
    }
  }
}

@Composable
private fun FocusSoundIcon(sound: FocusSound, modifier: Modifier, tint: Color) {
  sound.spec?.let { SoundIcon(it, modifier, tint) }
    ?: Icon(
      Icons.Outlined.VolumeOff,
      contentDescription = "Silence",
      modifier = modifier,
      tint = tint,
    )
}
