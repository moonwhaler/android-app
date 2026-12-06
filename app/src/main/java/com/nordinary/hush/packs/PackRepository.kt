package com.nordinary.hush.packs

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.nordinary.hush.R
import com.nordinary.hush.engine.SoundCatalog
import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.engine.source.recorded.BedSpec
import com.nordinary.hush.engine.source.recorded.ClipRef
import com.nordinary.hush.engine.source.recorded.ClipSource
import com.nordinary.hush.engine.source.recorded.LayerSpec
import com.nordinary.hush.engine.source.recorded.RecordedSpec
import com.nordinary.hush.models.SoundGroup
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.models.Text
import com.nordinary.hush.repository.PresetSoundRemover
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores installed sound packs in directories named after their ids, each holding the pack's
 * manifest, clips and source.
 */
@Singleton
class PackRepository @Inject constructor(
  @ApplicationContext context: Context,
  private val gson: Gson,
  private val presetSoundRemover: PresetSoundRemover,
) {

  private val root = File(context.filesDir, DIRECTORY)
  private val mutex = Mutex()
  private val installedFlow = MutableStateFlow<List<InstalledPack>?>(null)
  private var isRecovered = false

  /**
   * Emits the installed packs, ordered by name. Packs that fail to load are left out.
   */
  val installed: Flow<List<InstalledPack>> = installedFlow
    .onStart { if (installedFlow.value == null) mutex.withLock { reload() } }
    .filterNotNull()

  fun entries(): Flow<List<SoundCatalog.Entry>> = installed.map { packs -> packs.flatMap { it.entries() } }

  suspend fun get(id: String): InstalledPack? = installed.first().firstOrNull { it.pack.id == id }

  /**
   * Returns a new empty directory to extract a pack into before [commit].
   */
  suspend fun createStagingDir(): File {
    mutex.withLock { if (installedFlow.value == null) reload() }
    return withContext(Dispatchers.IO) { File(root, "$STAGING_PREFIX${UUID.randomUUID()}").apply { mkdirs() } }
  }

  /**
   * Installs the pack extracted to [staging], which must come from [createStagingDir], replacing an
   * installed pack with the same id.
   */
  suspend fun commit(staging: File, pack: SoundPack, source: PackSource) = withContext(NonCancellable) {
    mutex.withLock {
      withContext(Dispatchers.IO) {
        File(staging, SOURCE_FILE).writeText(gson.toJson(source))
        val dir = File(root, pack.id)
        val old = File(root, "$OLD_PREFIX${pack.id}")
        old.deleteRecursively()
        if (dir.exists() && !dir.renameTo(old)) throw IOException("cannot move $dir")
        if (!staging.renameTo(dir)) {
          old.renameTo(dir)
          throw IOException("cannot move $staging")
        }

        old.deleteRecursively()
      }

      reload()
    }
  }

  /**
   * Deletes the pack with [id] and removes its sounds from the saved presets. Presets that contain no
   * other sound are deleted with their shortcuts.
   *
   * @return the ids of the deleted presets.
   */
  suspend fun remove(id: String): List<String> = withContext(NonCancellable) {
    val pack = get(id) ?: return@withContext emptyList()
    val deletedPresetIds = presetSoundRemover.removeSounds(pack.soundIds)
    mutex.withLock {
      withContext(Dispatchers.IO) { pack.dir.deleteRecursively() }
      reload()
    }

    deletedPresetIds
  }

  /**
   * Deletes a directory from [createStagingDir].
   */
  suspend fun discard(staging: File) {
    withContext(NonCancellable + Dispatchers.IO) { staging.deleteRecursively() }
  }

  private suspend fun reload() {
    installedFlow.value = withContext(Dispatchers.IO) {
      root.mkdirs()
      if (!isRecovered) {
        recover()
        isRecovered = true
      }

      root.listFiles { file -> file.isDirectory && !file.name.startsWith(".") }
        .orEmpty()
        .mapNotNull(::load)
        .sortedBy { it.pack.name.lowercase() }
    }
  }

  private fun recover() {
    root.listFiles().orEmpty().forEach { file ->
      when {
        file.name.startsWith(STAGING_PREFIX) -> file.deleteRecursively()

        file.name.startsWith(OLD_PREFIX) -> {
          val dir = File(root, file.name.removePrefix(OLD_PREFIX))
          if (dir.exists() || !file.renameTo(dir)) file.deleteRecursively()
        }
      }
    }
  }

  private fun load(dir: File): InstalledPack? {
    return try {
      val pack = PackManifest.parse(File(dir, PackManifest.FILE_NAME).readText(), gson)
      if (pack.id != dir.name) throw InvalidPackException("pack id ${pack.id} in ${dir.name}")
      val source = gson.fromJson(File(dir, SOURCE_FILE).readText(), PackSource::class.java)
      InstalledPack(pack, source, dir)
    } catch (e: Exception) {
      Log.w(LOG_TAG, "load: skipping pack ${dir.name}", e)
      null
    }
  }

  private companion object {
    const val LOG_TAG = "PackRepository"
    const val DIRECTORY = "packs"
    const val SOURCE_FILE = "source.json"
    const val STAGING_PREFIX = ".staging-"
    const val OLD_PREFIX = ".old-"
  }
}

data class InstalledPack(val pack: SoundPack, val source: PackSource, val dir: File) {

  val soundIds: Set<String> get() = pack.sounds.mapTo(HashSet()) { soundId(pack.id, it.key) }

  fun entries(): List<SoundCatalog.Entry> = pack.sounds.map { sound ->
    val info = SoundInfo(
      id = soundId(pack.id, sound.key),
      group = sound.group,
      name = Text.Plain(sound.name),
      description = Text.Plain(sound.description),
      iconRes = ICONS[sound.icon] ?: GROUP_ICONS.getValue(sound.group),
      credits = sound.credits,
      pack = pack.name,
    )

    val spec = RecordedSpec(
      bed = sound.bed?.let { BedSpec(clipRef(it.clip), it.crossfadeFrames) },
      layers = sound.layers.map { layer -> LayerSpec(layer.clips.map(::clipRef), layer.params) },
    )

    SoundCatalog.Entry(info, SoundCatalog.Source.Recorded(spec))
  }

  private fun clipRef(clip: PackClip) = ClipRef(ClipSource.File(File(dir, clip.file).path), clip.frames)

  companion object {
    fun soundId(packId: String, key: String) = "${SoundLibrary.PACK_ID_PREFIX}$packId.$key"

    private val ICONS = mapOf(
      "noise" to R.drawable.ic_sound_noise,
      "rain" to R.drawable.ic_sound_rain,
      "rumble" to R.drawable.ic_sound_rumble,
      "surf" to R.drawable.ic_sound_surf,
      "wind" to R.drawable.ic_sound_wind,
    )

    private val GROUP_ICONS = mapOf(
      SoundGroup.NOISE to R.drawable.ic_sound_noise,
      SoundGroup.WATER to R.drawable.ic_sound_rain,
      SoundGroup.NATURE to R.drawable.ic_sound_wind,
      SoundGroup.PLACES to R.drawable.ic_sound_rumble,
      SoundGroup.HOME to R.drawable.ic_sound_rumble,
    )
  }
}
