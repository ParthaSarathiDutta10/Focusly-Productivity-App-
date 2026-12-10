package com.focusly.app.feature.sounds

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.audio.*
import com.focusly.app.core.database.SoundMixEntity
import com.focusly.app.core.designsystem.*
import kotlin.math.ceil

private val NightCard = Color(0xFF20123B)
private val NightRaised = Color(0xFF30204D)
private val VividPurple = Color(0xFF8F55FF)

@Composable
fun SoundsScreen(viewModel: SoundsViewModel = hiltViewModel()) {
  val ui by viewModel.state.collectAsStateWithLifecycle()
  var timerDialog by remember { mutableStateOf(false) }
  var saveDialog by remember { mutableStateOf(false) }
  var renameMix by remember { mutableStateOf<SoundMixEntity?>(null) }
  var deleteMix by remember { mutableStateOf<SoundMixEntity?>(null) }
  val context = LocalContext.current
  val notificationPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
  val requestPlaybackPermission = {
    if (
      Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    )
      notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
  }
  val toggleSound: (String) -> Unit = { id ->
    requestPlaybackPermission()
    viewModel.toggleSound(id)
  }

  BoxWithConstraints(Modifier.fillMaxSize()) {
    val columns = if (maxWidth < 360.dp || LocalDensity.current.fontScale >= 1.3f) 2 else 3
    LazyColumn(
      Modifier.fillMaxSize().testTag("sounds-list"),
      contentPadding =
        PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 8.dp,
          bottom = if (ui.audio.tracks.isNotEmpty()) 110.dp else 24.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      item { SoundsTabs(ui.section, viewModel::navigate, onTimer = { timerDialog = true }) }
      when (ui.section) {
        SoundsSection.SOUNDS -> {
          item { NightHero(ui.audio.tracks.size, ui.compositionName) }
          item { CategorySelector(ui.category, viewModel::selectCategory) }
          item {
            OutlinedTextField(
              value = ui.query,
              onValueChange = viewModel::query,
              modifier = Modifier.fillMaxWidth().testTag("sound-search"),
              placeholder = { Text("Find your sound", fontSize = 13.sp) },
              leadingIcon = { Icon(Icons.Outlined.Search, null) },
              singleLine = true,
              shape = RoundedCornerShape(20.dp),
            )
          }
          if (ui.audio.tracks.isNotEmpty())
            item {
              ActiveMix(
                ui,
                viewModel,
                onAdd = { viewModel.selectCategory(null) },
                onSave = { saveDialog = true },
              )
            }
          item { SectionLabel("Sound Catalog", "Tap to add / layer") }
          val catalog =
            SoundCatalog.all.filter {
              (ui.category == null || it.category == ui.category) &&
                (ui.query.isBlank() || it.name.contains(ui.query, ignoreCase = true))
            }
          SoundCategory.entries.forEach { category ->
            val sounds = catalog.filter { it.category == category }
            if (sounds.isNotEmpty()) {
              item(key = "category-${category.name}") { SoundCategoryHeader(category, sounds.size) }
              items(sounds.chunked(columns), key = { it.first().id }) { row ->
                SoundGridRow(row, columns, ui, toggleSound, viewModel::favorite)
              }
            }
          }
          if (catalog.isEmpty()) item { Text("No sounds match your search.", color = TextMuted) }
          item {
            SectionLabel("Dream Journeys", "Explore All") {
              viewModel.navigate(SoundsSection.JOURNEYS)
            }
          }
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              items(SoundJourneys) { journey ->
                JourneyCard(journey, Modifier.width(230.dp)) {
                  requestPlaybackPermission()
                  viewModel.journey(journey)
                }
              }
            }
          }
          item { Text("37 sounds • available offline", color = TextMuted, fontSize = 11.sp) }
        }
        SoundsSection.JOURNEYS -> {
          item {
            Text(
              "Dream Journeys",
              fontSize = 25.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextPrimary,
            )
          }
          item {
            Text(
              "Curated layers for a slower evening. Each journey replaces the current mix.",
              color = TextMuted,
              fontSize = 13.sp,
            )
          }
          items(SoundJourneys) { journey ->
            JourneyCard(journey, Modifier.fillMaxWidth()) {
              requestPlaybackPermission()
              viewModel.journey(journey)
            }
          }
        }
        SoundsSection.MY_SOUNDS -> {
          item { SectionLabel("My Sounds", "New Mix", viewModel::newComposition) }
          if (ui.mixes.isEmpty())
            item {
              EmptyState(
                "No mixes saved",
                "Create a composition and keep it on this device.",
                "New composition",
                viewModel::newComposition,
              )
            }
          items(ui.mixes, key = { it.id }) { mix ->
            SavedMixCard(
              mix,
              viewModel.tracksFor(mix.id),
              onPlay = {
                requestPlaybackPermission()
                viewModel.playMix(mix)
              },
              onEdit = { viewModel.editMix(mix) },
              onRename = { renameMix = mix },
              onDelete = { deleteMix = mix },
            )
          }
        }
        SoundsSection.FAVORITES -> {
          item { SectionLabel("Favorite Sounds") }
          val favorites =
            SoundCatalog.all.filter { it.id in ui.favorites } +
              ui.favorites
                .filter { id -> SoundCatalog.all.none { it.id == id } }
                .sorted()
                .mapNotNull(SoundCatalog::find)
          if (favorites.isEmpty())
            item {
              EmptyState(
                "Keep your favorites close",
                "Use the heart on a sound tile to save it.",
                "Explore sounds",
                { viewModel.navigate(SoundsSection.SOUNDS) },
              )
            }
          items(favorites.chunked(columns)) { row ->
            SoundGridRow(row, columns, ui, toggleSound, viewModel::favorite)
          }
          item {
            PrimaryButton(
              "Save current combination",
              { saveDialog = true },
              enabled = ui.audio.tracks.isNotEmpty(),
            )
          }
        }
        SoundsSection.COMPOSER -> {
          item {
            SectionLabel("My Composition", "New Sounds") {
              viewModel.navigate(SoundsSection.SOUNDS)
            }
          }
          item {
            OutlinedTextField(
              ui.compositionName,
              viewModel::compositionName,
              Modifier.fillMaxWidth(),
              label = { Text("Mix name") },
              singleLine = true,
              shape = RoundedCornerShape(18.dp),
            )
          }
          item {
            Text(
              "SOUNDS (${ui.audio.tracks.size}/10)",
              fontSize = 12.sp,
              color = Purple,
              fontWeight = FontWeight.SemiBold,
            )
          }
          item {
            ActiveMix(
              ui.copy(expanded = true),
              viewModel,
              onAdd = { viewModel.navigate(SoundsSection.SOUNDS) },
              onSave = { viewModel.saveMix(ui.compositionName) },
            )
          }
          item {
            PrimaryButton(
              "Add Sounds",
              { viewModel.navigate(SoundsSection.SOUNDS) },
              color = VividPurple,
            )
          }
          item {
            PrimaryButton(
              if (ui.editingId == null) "Save Composition" else "Save Changes",
              { viewModel.saveMix(ui.compositionName) },
              enabled = ui.audio.tracks.isNotEmpty() && ui.compositionName.isNotBlank(),
            )
          }
        }
        SoundsSection.SETTINGS -> {
          item {
            Text(
              "Sound Settings",
              color = TextPrimary,
              fontSize = 24.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
          item {
            AppCard {
              Text("Master Volume", color = TextPrimary, fontWeight = FontWeight.Medium)
              Text(
                "${(ui.audio.masterVolume * 100).toInt()}% • applies to sleep and focus sounds",
                fontSize = 12.sp,
                color = TextMuted,
              )
              Slider(
                ui.audio.masterVolume,
                viewModel.audio::setMasterVolume,
                colors = SliderDefaults.colors(thumbColor = Purple, activeTrackColor = VividPurple),
              )
              ToggleRow(
                "Timer fade-out",
                "Fade sleep layers for 30 seconds after expiry",
                ui.audio.fadeEnabled,
                viewModel::fade,
              )
              ToggleRow(
                "Local Premium access",
                "Unlock the visual premium catalog on this device",
                ui.premium,
                viewModel::premium,
              )
            }
          }
          item { PrimaryButton("Sleep Timer", { timerDialog = true }) }
          item {
            Text(
              "Your sound library is stored on this device and available offline.",
              color = TextMuted,
              fontSize = 12.sp,
            )
          }
        }
      }
    }
    if (ui.audio.tracks.isNotEmpty())
      MiniPlayer(
        ui,
        Modifier.align(Alignment.BottomCenter).padding(16.dp),
        onToggle = {
          requestPlaybackPermission()
          viewModel.togglePlayback()
        },
        onTimer = { timerDialog = true },
        onSave = { saveDialog = true },
        onExpand = {
          viewModel.navigate(SoundsSection.SOUNDS)
          if (!ui.expanded) viewModel.toggleExpanded()
        },
      )
  }
  if (timerDialog)
    SleepTimerDialog(
      ui.audio,
      onDismiss = { timerDialog = false },
      onSet = { minutes, fade ->
        if (minutes != null) viewModel.audio.setSleepSessionDuration(minutes)
        viewModel.audio.setSleepTimer(minutes?.times(60_000L), fade)
        timerDialog = false
      },
      onSessionEnd = { fade -> viewModel.audio.endCurrentSleepSession(fade); timerDialog = false },
    )
  if (saveDialog)
    NameDialog(
      "Save Mix",
      ui.compositionName.ifBlank { "My Night Mix" },
      onDismiss = { saveDialog = false },
    ) {
      viewModel.saveMix(it)
      saveDialog = false
    }
  renameMix?.let { mix ->
    NameDialog("Rename Mix", mix.name, onDismiss = { renameMix = null }) {
      viewModel.renameMix(mix, it)
      renameMix = null
    }
  }
  deleteMix?.let { mix ->
    AlertDialog(
      onDismissRequest = { deleteMix = null },
      title = { Text("Delete ${mix.name}?") },
      text = { Text("The saved mix will be removed from this device.") },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.deleteMix(mix.id)
            deleteMix = null
          }
        ) {
          Text("Delete")
        }
      },
      dismissButton = { TextButton(onClick = { deleteMix = null }) { Text("Cancel") } },
    )
  }
  (ui.message ?: ui.audio.error)?.let { message ->
    AlertDialog(
      onDismissRequest = viewModel::dismissMessage,
      text = { Text(message) },
      confirmButton = { TextButton(onClick = viewModel::dismissMessage) { Text("OK") } },
    )
  }
}

@Composable
private fun SoundsTabs(
  selected: SoundsSection,
  onSelect: (SoundsSection) -> Unit,
  onTimer: () -> Unit,
) {
  LazyRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items(
      listOf(
        "Sounds" to SoundsSection.SOUNDS,
        "Journeys" to SoundsSection.JOURNEYS,
        "My Sounds" to SoundsSection.MY_SOUNDS,
        "Favorites" to SoundsSection.FAVORITES,
      )
    ) { (title, section) ->
      SoundSelectorPill(title, selected == section) { onSelect(section) }
    }
    item {
      IconButton(onClick = onTimer) { Icon(Icons.Outlined.Timer, "Sleep timer", tint = Purple) }
    }
    item {
      IconButton(onClick = { onSelect(SoundsSection.SETTINGS) }) {
        Icon(Icons.Outlined.Tune, "Sound settings", tint = Purple)
      }
    }
  }
}

@Composable
private fun NightHero(count: Int, mixName: String) {
  Box(
    Modifier.fillMaxWidth()
      .height(190.dp)
      .background(
        Brush.verticalGradient(listOf(Color(0xFF160A32), Color(0xFF4C2585), Color(0xFF221141))),
        RoundedCornerShape(26.dp),
      )
  ) {
    Canvas(Modifier.fillMaxSize()) {
      val moon = Offset(size.width * .86f, size.height * .2f)
      drawCircle(Color(0xFFE0D1FF), 23.dp.toPx(), moon)
      drawCircle(Color(0xFF251040), 23.dp.toPx(), moon + Offset(10.dp.toPx(), -5.dp.toPx()))
      listOf(.12f to .16f, .65f to .22f, .48f to .1f, .77f to .4f, .93f to .55f).forEach { (x, y) ->
        drawCircle(
          Color(0xFFCEB9FF).copy(alpha = .5f),
          1.5.dp.toPx(),
          Offset(size.width * x, size.height * y),
        )
      }
      val forest =
        Path().apply {
          moveTo(0f, size.height)
          for (i in 0..12) {
            lineTo(size.width * i / 12f, size.height * .89f)
            lineTo(size.width * (i + .5f) / 12f, size.height * (.73f + (i % 3) * .04f))
          }
          lineTo(size.width, size.height)
          close()
        }
      drawPath(forest, Color(0xFF100D21))
    }
    Column(Modifier.padding(20.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
      Text("●  NOCTURNE IMMERSION", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
      Column {
        Text(
          "Sleep Sounds",
          fontSize = 29.sp,
          fontWeight = FontWeight.SemiBold,
          color = Color(0xFFE2D1FF),
        )
        Text(
          "Create your personal nocturnal sanctuary",
          color = Color(0xFFB9A1DC),
          fontSize = 13.sp,
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          Icons.Outlined.Nightlight,
          null,
          tint = Color(0xFFFFD878),
          modifier = Modifier.size(19.dp),
        )
        Text(
          "  ${mixName.ifBlank { "Rainy Sanctuary" }}",
          color = TextPrimary,
          fontSize = 12.sp,
          modifier = Modifier.weight(1f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          "$count sounds active",
          color = Purple,
          fontSize = 10.sp,
          modifier =
            Modifier.background(NightRaised, RoundedCornerShape(12.dp))
              .padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun CategorySelector(selected: SoundCategory?, onSelect: (SoundCategory?) -> Unit) {
  LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    item { SoundSelectorPill("All", selected == null) { onSelect(null) } }
    items(SoundCategory.entries) { category ->
      SoundSelectorPill(category.title, selected == category, category) { onSelect(category) }
    }
  }
}

@Composable
private fun SoundSelectorPill(
  text: String,
  selected: Boolean,
  category: SoundCategory? = null,
  onClick: () -> Unit,
) {
  Row(
    Modifier.clip(RoundedCornerShape(24.dp))
      .background(if (selected) VividPurple else CardRaised)
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (category != null)
      Icon(soundCategoryIcon(category), null, tint = Color.White, modifier = Modifier.size(15.dp))
    Text(text, color = Color.White, fontSize = 12.sp, maxLines = 1)
  }
}

@Composable
private fun SoundCategoryHeader(category: SoundCategory, count: Int) {
  Row(
    Modifier.fillMaxWidth().testTag("sound-category-${category.name.lowercase()}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(9.dp),
  ) {
    Icon(soundCategoryIcon(category), null, tint = Purple, modifier = Modifier.size(22.dp))
    Text(
      category.title,
      modifier = Modifier.weight(1f),
      color = TextPrimary,
      fontSize = 17.sp,
      fontWeight = FontWeight.SemiBold,
    )
    Text("$count sounds", color = TextMuted, fontSize = 11.sp)
  }
}

@Composable
private fun ActiveMix(
  ui: SoundsUiState,
  viewModel: SoundsViewModel,
  onAdd: () -> Unit,
  onSave: () -> Unit,
) {
  AppCard(color = NightCard) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Outlined.GraphicEq, null, tint = Purple, modifier = Modifier.size(19.dp))
      Column(Modifier.weight(1f).padding(start = 8.dp)) {
        Text("ACTIVE MIX", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TextPrimary)
        Text(
          "(${ui.audio.tracks.size}/10) ${if (ui.audio.fading) "Fading out" else if (ui.audio.sleepPlaying) "Playing" else "Paused"}",
          color = Purple,
          fontSize = 11.sp,
        )
      }
      TextButton(onClick = viewModel.audio::stopAll) {
        Text("Clear", color = Purple, fontSize = 11.sp)
      }
      IconButton(onClick = viewModel::toggleExpanded) {
        Icon(
          if (ui.expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
          "Expand or collapse mixer",
          tint = Purple,
        )
      }
    }
    if (ui.expanded) {
      ui.audio.tracks.forEach { (id, volume) ->
        SoundCatalog.find(id)?.let { sound ->
          TrackRow(
            sound,
            volume,
            { viewModel.audio.setTrackVolume(id, it) },
            { viewModel.audio.stopSound(id) },
          )
        }
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onAdd, modifier = Modifier.weight(1f)) {
          Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
          Text("Add Sound", fontSize = 12.sp)
        }
        TextButton(
          onClick = onSave,
          modifier = Modifier.weight(1f),
          enabled = ui.audio.tracks.isNotEmpty(),
        ) {
          Icon(Icons.Outlined.BookmarkBorder, null, Modifier.size(16.dp))
          Text("Save Mix", fontSize = 12.sp)
        }
      }
    }
  }
}

@Composable
private fun TrackRow(
  sound: SoundSpec,
  volume: Float,
  onVolume: (Float) -> Unit,
  onRemove: () -> Unit,
) {
  Column(
    Modifier.fillMaxWidth()
      .padding(top = 8.dp)
      .background(NightRaised, RoundedCornerShape(15.dp))
      .padding(horizontal = 12.dp, vertical = 8.dp)
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      SoundIcon(sound, modifier = Modifier.size(22.dp))
      Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
        Text(sound.name, color = TextPrimary, fontSize = 13.sp)
        Text(
          sound.description,
          color = Color(0xFFAB8FD4),
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text("${(volume * 100).toInt()}%", color = TextPrimary, fontSize = 10.sp)
      IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
        Icon(
          Icons.Outlined.Close,
          "Remove ${sound.name}",
          tint = Purple,
          modifier = Modifier.size(18.dp),
        )
      }
    }
    Slider(
      value = volume,
      onValueChange = onVolume,
      modifier = Modifier.fillMaxWidth().testTag("track-volume-${sound.id}").height(32.dp),
      colors =
        SliderDefaults.colors(
          thumbColor = Color(0xFFE4CDFF),
          activeTrackColor = VividPurple,
          inactiveTrackColor = Color(0xFF160C2C),
        ),
    )
  }
}

@Composable
private fun SoundGridRow(
  sounds: List<SoundSpec>,
  columns: Int,
  ui: SoundsUiState,
  onToggle: (String) -> Unit,
  onFavorite: (String) -> Unit,
) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    sounds.forEach { sound ->
      val active = sound.id in ui.audio.tracks
      val locked = sound.premium && !ui.premium
      Column(
        Modifier.weight(1f)
          .testTag("sound-${sound.id}")
          .semantics { stateDescription = if (active) "Playing" else "Available" }
          .heightIn(min = 118.dp)
          .background(if (active) NightRaised else Card, RoundedCornerShape(18.dp))
          .then(
            if (active)
              Modifier.border(1.dp, VividPurple.copy(alpha = .65f), RoundedCornerShape(18.dp))
            else Modifier
          )
          .clickable { onToggle(sound.id) }
          .padding(top = 8.dp, start = 3.dp, end = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          Modifier.size(42.dp).background(if (active) VividPurple else CardRaised, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          if (locked)
            Icon(
              Icons.Outlined.Lock,
              "Premium sound",
              tint = if (active) Color.White else TextMuted,
              modifier = Modifier.size(24.dp),
            )
          else
            SoundIcon(
              sound,
              modifier = Modifier.size(25.dp),
              tint = if (active) Color.White else Purple,
            )
        }
        Text(
          sound.name,
          color = TextPrimary,
          fontSize = 12.sp,
          modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
          textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        IconButton(onClick = { onFavorite(sound.id) }, modifier = Modifier.size(48.dp)) {
          Icon(
            if (sound.id in ui.favorites) Icons.Outlined.Favorite
            else Icons.Outlined.FavoriteBorder,
            "Favorite ${sound.name}",
            tint = if (sound.id in ui.favorites) Purple else TextMuted.copy(alpha = .6f),
            modifier = Modifier.size(14.dp),
          )
        }
      }
    }
    repeat(columns - sounds.size) { Spacer(Modifier.weight(1f)) }
  }
}

@Composable
private fun JourneyCard(journey: SoundJourney, modifier: Modifier, onPlay: () -> Unit) {
  AppCard(modifier = modifier.clickable(onClick = onPlay)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier.size(46.dp)
          .background(
            Brush.linearGradient(listOf(VividPurple, Color(0xFF271249))),
            RoundedCornerShape(14.dp),
          ),
        contentAlignment = Alignment.Center,
      ) {
        Text(journey.glyph, fontSize = 27.sp, color = Color(0xFFE9DCFF))
      }
      Column(Modifier.weight(1f).padding(start = 12.dp)) {
        Text(journey.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(journey.subtitle, color = TextMuted, fontSize = 11.sp)
      }
      Icon(
        Icons.Outlined.PlayArrow,
        "Play ${journey.name}",
        tint = Purple,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
private fun SavedMixCard(
  mix: SoundMixEntity,
  tracks: Map<String, Float>,
  onPlay: () -> Unit,
  onEdit: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
) {
  var menu by remember { mutableStateOf(false) }
  AppCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(mix.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Text("${tracks.size} sounds • saved locally", color = TextMuted, fontSize = 12.sp)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          tracks.keys.take(5).forEach { id ->
            SoundCatalog.find(id)?.let { sound ->
              SoundIcon(sound, modifier = Modifier.size(22.dp))
            }
          }
        }
      }
      IconButton(onClick = onPlay) {
        Icon(Icons.Outlined.PlayArrow, "Play ${mix.name}", tint = Purple)
      }
      Box {
        IconButton(onClick = { menu = true }) {
          Icon(Icons.Outlined.MoreVert, "Mix options", tint = TextMuted)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
          DropdownMenuItem(
            text = { Text("Edit composition") },
            onClick = {
              menu = false
              onEdit()
            },
          )
          DropdownMenuItem(
            text = { Text("Rename") },
            onClick = {
              menu = false
              onRename()
            },
          )
          DropdownMenuItem(
            text = { Text("Delete") },
            onClick = {
              menu = false
              onDelete()
            },
          )
        }
      }
    }
  }
}

@Composable
private fun MiniPlayer(
  ui: SoundsUiState,
  modifier: Modifier,
  onToggle: () -> Unit,
  onTimer: () -> Unit,
  onSave: () -> Unit,
  onExpand: () -> Unit,
) {
  Row(
    modifier
      .fillMaxWidth()
      .background(Color(0xFF1B1031), RoundedCornerShape(28.dp))
      .border(1.dp, NightRaised, RoundedCornerShape(28.dp))
      .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    TextButton(onClick = onTimer) {
      Icon(Icons.Outlined.Timer, null, Modifier.size(16.dp))
      Text(
        if (ui.audio.timerEndAt == null) "Timer"
        else "${ceil(ui.audio.timerRemainingMillis / 60_000.0).toInt()} min",
        fontSize = 11.sp,
      )
    }
    IconButton(
      onClick = onToggle,
      modifier =
        Modifier.size(52.dp)
          .background(Brush.radialGradient(listOf(Color(0xFFA67AFF), VividPurple)), CircleShape),
    ) {
      Icon(
        if (ui.audio.sleepPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
        if (ui.audio.sleepPlaying) "Pause all sleep sounds" else "Resume all sleep sounds",
        tint = Color.White,
        modifier = Modifier.size(28.dp),
      )
    }
    IconButton(onClick = onSave) {
      Icon(Icons.Outlined.BookmarkBorder, "Save current mix", tint = Purple)
    }
    IconButton(onClick = onExpand) {
      Icon(Icons.Outlined.KeyboardArrowUp, "Open active mixer", tint = Purple)
    }
  }
}

@Composable
private fun SleepTimerDialog(
  audio: AudioState,
  onDismiss: () -> Unit,
  onSet: (Long?, Boolean) -> Unit,
  onSessionEnd: (Boolean) -> Unit,
) {
  var minutes by remember {
    mutableStateOf(
      if (audio.timerEndAt == null) 45L else ceil(audio.timerRemainingMillis / 60_000.0).toLong()
    )
  }
  var custom by remember { mutableStateOf("") }
  var fade by remember { mutableStateOf(audio.fadeEnabled) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Sleep Timer") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Auto-Off applies to your sleep mix, including background playback.", color = TextMuted, fontSize = 13.sp)
        listOf(listOf(15L, 30L, 45L), listOf(60L, 90L, 120L)).forEach { row ->
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { preset ->
              Pill("$preset min", Purple, minutes == preset && custom.isBlank()) {
                minutes = preset
                custom = ""
              }
            }
          }
        }
        OutlinedTextField(
          custom,
          { custom = it.filter(Char::isDigit).take(4) },
          label = { Text("Custom minutes (1–1440)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        ToggleRow("Fade out", "30 seconds of gentle fading after expiry", fade, { fade = it })
        TextButton({ onSessionEnd(fade) }) { Text("End of sleep session · ${audio.sessionMinutes} min") }
        Text("Looped sounds have no natural ending. This starts your saved finite session duration.", color = TextMuted, fontSize = 11.sp)
        TextButton(onClick = { onSet(null, fade) }) { Text("Turn timer off") }
      }
    },
    confirmButton = {
      TextButton(onClick = { onSet(custom.toLongOrNull()?.coerceIn(1, 1440) ?: minutes, fade) }) {
        Text("Set Timer")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun NameDialog(
  title: String,
  initial: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var name by remember(initial) { mutableStateOf(initial) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      OutlinedTextField(name, { name = it.take(80) }, label = { Text("Name") }, singleLine = true)
    },
    confirmButton = {
      TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
