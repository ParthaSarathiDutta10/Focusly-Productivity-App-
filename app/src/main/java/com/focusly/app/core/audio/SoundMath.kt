package com.focusly.app.core.audio

object SoundMath {
  fun remainingMillis(endAt: Long?, now: Long): Long =
    endAt?.let { (it - now).coerceAtLeast(0L) } ?: 0L

  fun fadeMultiplier(elapsed: Long, duration: Long): Float =
    if (duration <= 0) 0f else (1f - elapsed.toFloat() / duration).coerceIn(0f, 1f)

  fun volume(value: Float): Float = if (value.isFinite()) value.coerceIn(0f, 1f) else .5f

  fun encode(tracks: Map<String, Float>): String =
    tracks.entries.joinToString("|") { "${it.key}:${volume(it.value)}" }

  fun decode(value: String): Map<String, Float> =
    value
      .split('|')
      .mapNotNull {
        val pair = it.split(':', limit = 2)
        val level = pair.getOrNull(1)?.toFloatOrNull()
        if (pair.firstOrNull().isNullOrBlank() || level == null) null else pair[0] to volume(level)
      }
      .take(10)
      .toMap()
}
