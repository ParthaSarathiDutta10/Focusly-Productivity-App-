package com.focusly.app.core.designsystem

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.focusly.app.core.audio.SoundCategory
import com.focusly.app.core.audio.SoundIcon as SoundSymbol
import com.focusly.app.core.audio.SoundSpec

/** Shared, scalable artwork for the sleep mixer and focus sound picker. */
@Composable
fun SoundIcon(sound: SoundSpec, modifier: Modifier = Modifier.size(24.dp), tint: Color = Purple) {
  Icon(soundImageVector(sound), contentDescription = null, modifier = modifier, tint = tint)
}

fun soundCategoryIcon(category: SoundCategory): ImageVector =
  when (category) {
    SoundCategory.RAIN -> Icons.Outlined.Thunderstorm
    SoundCategory.NATURE -> Icons.Outlined.Forest
    SoundCategory.WATER -> Icons.Outlined.Waves
    SoundCategory.MEDITATION -> Icons.Outlined.SelfImprovement
    SoundCategory.CITY -> Icons.Outlined.LocalCafe
  }

private fun soundImageVector(sound: SoundSpec): ImageVector =
  when (sound.icon) {
    SoundSymbol.RAIN -> RainArtwork
    SoundSymbol.HEAVY_RAIN -> HeavyRainArtwork
    SoundSymbol.UMBRELLA -> Icons.Outlined.BeachAccess
    SoundSymbol.THUNDER -> Icons.Outlined.FlashOn
    SoundSymbol.THUNDER_RAIN -> Icons.Outlined.Thunderstorm
    SoundSymbol.STORM -> Icons.Outlined.Thunderstorm
    SoundSymbol.WIND -> Icons.Outlined.Air
    SoundSymbol.FOREST -> Icons.Outlined.Forest
    SoundSymbol.NIGHT_FOREST -> NightForestArtwork
    SoundSymbol.RAINY_FOREST -> RainyForestArtwork
    SoundSymbol.BIRD -> BirdArtwork
    SoundSymbol.CRICKET -> CricketArtwork
    SoundSymbol.OWL -> OwlArtwork
    SoundSymbol.FROG -> FrogArtwork
    SoundSymbol.FIRE -> Icons.Outlined.LocalFireDepartment
    SoundSymbol.WAVES -> Icons.Outlined.Waves
    SoundSymbol.RIVER -> RiverArtwork
    SoundSymbol.FAST_RIVER -> FastRiverArtwork
    SoundSymbol.MEDITATION -> Icons.Outlined.SelfImprovement
    SoundSymbol.SINGING_BOWL -> SingingBowlArtwork
    SoundSymbol.BELL -> Icons.Outlined.NotificationsNone
    SoundSymbol.PIANO -> Icons.Outlined.Piano
    SoundSymbol.COFFEE -> Icons.Outlined.LocalCafe
    SoundSymbol.CLASSROOM -> Icons.Outlined.School
    SoundSymbol.KEYBOARD -> Icons.Outlined.Keyboard
    SoundSymbol.CITY -> Icons.Outlined.LocationCity
    SoundSymbol.COUNTDOWN -> Icons.Outlined.Timer
    SoundSymbol.CLOCK -> Icons.Outlined.Schedule
  }

private fun artwork(name: String, draw: PathBuilder.() -> Unit): ImageVector =
  ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .apply {
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.65f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = draw,
      )
    }
    .build()

private fun PathBuilder.cloud() {
  moveTo(6f, 13f)
  curveTo(1f, 13f, 1f, 6f, 6f, 6f)
  curveTo(8f, 1f, 15f, 2f, 16f, 7f)
  curveTo(22f, 6f, 23f, 13f, 18f, 13f)
  lineTo(6f, 13f)
}

private val RainArtwork =
  artwork("Rain") {
    cloud()
    moveTo(7f, 17f)
    lineTo(6f, 20f)
    moveTo(12f, 16f)
    lineTo(11f, 19f)
    moveTo(17f, 17f)
    lineTo(16f, 20f)
  }

private val HeavyRainArtwork =
  artwork("Heavy rain") {
    cloud()
    moveTo(6f, 16f)
    lineTo(4f, 21f)
    moveTo(10f, 16f)
    lineTo(8f, 21f)
    moveTo(14f, 16f)
    lineTo(12f, 21f)
    moveTo(18f, 16f)
    lineTo(16f, 21f)
    moveTo(22f, 16f)
    lineTo(20f, 21f)
  }

private fun PathBuilder.pine() {
  moveTo(8f, 4f)
  lineTo(3f, 11f)
  lineTo(5f, 11f)
  lineTo(1f, 17f)
  lineTo(15f, 17f)
  lineTo(11f, 11f)
  lineTo(13f, 11f)
  close()
  moveTo(8f, 17f)
  lineTo(8f, 21f)
}

private val NightForestArtwork =
  artwork("Night forest") {
    pine()
    moveTo(20f, 2f)
    curveTo(13f, 2f, 13f, 11f, 20f, 11f)
    curveTo(17f, 8f, 17f, 5f, 20f, 2f)
  }

private val RainyForestArtwork =
  artwork("Rainy forest") {
    pine()
    moveTo(17f, 3f)
    lineTo(16f, 6f)
    moveTo(22f, 5f)
    lineTo(21f, 8f)
    moveTo(19f, 12f)
    lineTo(18f, 15f)
    moveTo(22f, 18f)
    lineTo(21f, 21f)
  }

private val BirdArtwork =
  artwork("Bird") {
    moveTo(3f, 14f)
    lineTo(2f, 9f)
    lineTo(8f, 12f)
    curveTo(10f, 13f, 11f, 10f, 12f, 7f)
    curveTo(14f, 3f, 19f, 4f, 20f, 8f)
    lineTo(23f, 10f)
    lineTo(20f, 11f)
    curveTo(20f, 19f, 8f, 20f, 3f, 14f)
    close()
    moveTo(16.5f, 8f)
    lineTo(16.6f, 8f)
    moveTo(8f, 14f)
    curveTo(10f, 17f, 14f, 17f, 16f, 13f)
    moveTo(11f, 19f)
    lineTo(11f, 22f)
    moveTo(15f, 19f)
    lineTo(15f, 22f)
  }

private val CricketArtwork =
  artwork("Cricket") {
    moveTo(8f, 10f)
    curveTo(5f, 6f, 1f, 7f, 2f, 11f)
    curveTo(3f, 15f, 8f, 16f, 18f, 16f)
    curveTo(15f, 12f, 12f, 10f, 8f, 10f)
    close()
    moveTo(4f, 8f)
    lineTo(2f, 3f)
    moveTo(6f, 8f)
    lineTo(8f, 3f)
    moveTo(8f, 13f)
    lineTo(6f, 19f)
    lineTo(3f, 21f)
    moveTo(11f, 13f)
    lineTo(17f, 7f)
    lineTo(21f, 20f)
    moveTo(15f, 16f)
    lineTo(12f, 21f)
    lineTo(17f, 21f)
  }

private val OwlArtwork =
  artwork("Owl") {
    moveTo(4f, 8f)
    lineTo(3f, 3f)
    lineTo(8f, 6f)
    curveTo(10f, 5f, 14f, 5f, 16f, 6f)
    lineTo(21f, 3f)
    lineTo(20f, 8f)
    curveTo(23f, 15f, 20f, 21f, 12f, 21f)
    curveTo(4f, 21f, 1f, 15f, 4f, 8f)
    close()
    moveTo(12f, 11f)
    curveTo(12f, 6f, 4f, 6f, 4f, 11f)
    curveTo(4f, 16f, 12f, 16f, 12f, 11f)
    curveTo(12f, 6f, 20f, 6f, 20f, 11f)
    curveTo(20f, 16f, 12f, 16f, 12f, 11f)
    moveTo(8f, 10.5f)
    lineTo(8f, 11.5f)
    moveTo(16f, 10.5f)
    lineTo(16f, 11.5f)
    moveTo(10f, 16f)
    lineTo(12f, 18f)
    lineTo(14f, 16f)
  }

private val FrogArtwork =
  artwork("Frog") {
    moveTo(4f, 11f)
    curveTo(0f, 4f, 10f, 2f, 10f, 9f)
    lineTo(14f, 9f)
    curveTo(14f, 2f, 24f, 4f, 20f, 11f)
    curveTo(26f, 20f, -2f, 20f, 4f, 11f)
    close()
    moveTo(6f, 7f)
    lineTo(6f, 8f)
    moveTo(18f, 7f)
    lineTo(18f, 8f)
    moveTo(7f, 13f)
    curveTo(9f, 16f, 15f, 16f, 17f, 13f)
    moveTo(5f, 18f)
    lineTo(2f, 21f)
    lineTo(7f, 21f)
    moveTo(19f, 18f)
    lineTo(22f, 21f)
    lineTo(17f, 21f)
  }

private val SingingBowlArtwork =
  artwork("Singing bowl") {
    moveTo(3f, 11f)
    lineTo(21f, 11f)
    curveTo(20f, 23f, 4f, 23f, 3f, 11f)
    close()
    moveTo(8f, 22f)
    lineTo(16f, 22f)
    moveTo(14f, 9f)
    lineTo(20f, 3f)
    moveTo(19f, 2f)
    lineTo(22f, 5f)
    moveTo(4f, 7f)
    curveTo(2f, 5f, 2f, 4f, 4f, 2f)
    moveTo(9f, 7f)
    curveTo(7f, 5f, 7f, 4f, 9f, 2f)
  }

private val RiverArtwork =
  artwork("River") {
    moveTo(4f, 2f)
    curveTo(19f, 7f, -3f, 12f, 6f, 22f)
    moveTo(16f, 2f)
    curveTo(30f, 7f, 7f, 14f, 18f, 22f)
    moveTo(11f, 6f)
    lineTo(14f, 6f)
    moveTo(8f, 17f)
    lineTo(12f, 17f)
  }

private val FastRiverArtwork =
  artwork("Fast river") {
    moveTo(3f, 3f)
    curveTo(14f, 7f, -2f, 13f, 4f, 21f)
    moveTo(17f, 3f)
    curveTo(29f, 7f, 12f, 13f, 19f, 21f)
    moveTo(7f, 8f)
    lineTo(15f, 8f)
    moveTo(12f, 5f)
    lineTo(15f, 8f)
    lineTo(12f, 11f)
    moveTo(7f, 16f)
    lineTo(15f, 16f)
    moveTo(12f, 13f)
    lineTo(15f, 16f)
    lineTo(12f, 19f)
  }
