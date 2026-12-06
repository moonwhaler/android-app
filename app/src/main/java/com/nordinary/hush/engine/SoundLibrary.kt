package com.nordinary.hush.engine

import android.util.Log
import com.nordinary.hush.models.Preset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * All sounds that Hush can play: the user's sounds from [userEntries] followed by [SoundCatalog].
 * If [userEntries] fails, the library holds only [SoundCatalog].
 */
class SoundLibrary(userEntries: Flow<List<SoundCatalog.Entry>>, scope: CoroutineScope) {

  /**
   * The library's entries, or `null` until the user's sounds are loaded.
   */
  val entries: StateFlow<List<SoundCatalog.Entry>?> = userEntries
    .catch { e ->
      Log.w(LOG_TAG, "failed to load the user's sounds", e)
      emit(emptyList())
    }
    .map { it + SoundCatalog.entries }
    .stateIn(scope, SharingStarted.Eagerly, null)

  /**
   * Waits until the user's sounds are loaded and returns the library's entries.
   */
  suspend fun snapshot(): List<SoundCatalog.Entry> = entries.filterNotNull().first()

  suspend fun find(soundId: String): SoundCatalog.Entry? {
    return SoundCatalog.find(soundId) ?: snapshot().firstOrNull { it.info.id == soundId }
  }

  /**
   * @return [preset] without the sounds that are not in the library, or `null` if none remain.
   */
  suspend fun playable(preset: Preset): Preset? {
    val ids = snapshot().mapTo(HashSet()) { it.info.id }
    return preset.withSounds { it in ids }
  }

  /**
   * Returns `false` for a sound that is not in the library. Before the user's sounds are loaded, it
   * returns `true` for every user sound id.
   */
  fun mayPlay(soundId: String): Boolean {
    if (SoundCatalog.find(soundId) != null) return true
    val loaded = entries.value ?: return soundId.startsWith(USER_ID_PREFIX)
    return loaded.any { it.info.id == soundId }
  }

  /**
   * @return [preset] without the sounds that [mayPlay] rejects, or `null` if none remain.
   */
  fun mayPlay(preset: Preset): Preset? = preset.withSounds(::mayPlay)

  private fun Preset.withSounds(predicate: (String) -> Boolean): Preset? {
    val kept = soundStates.filterKeys(predicate)
    return if (kept.isEmpty()) null else copy(soundStates = kept.toSortedMap())
  }

  companion object {
    /**
     * The prefix of the ids of the user's sounds.
     */
    const val USER_ID_PREFIX = "user."

    private const val LOG_TAG = "SoundLibrary"
  }
}
