package com.nordinary.hush.packs

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.nordinary.hush.R
import com.nordinary.hush.engine.SoundCatalog
import com.nordinary.hush.engine.source.recorded.BedSpec
import com.nordinary.hush.engine.source.recorded.ClipRef
import com.nordinary.hush.engine.source.recorded.ClipSource
import com.nordinary.hush.engine.source.recorded.LayerSpec
import com.nordinary.hush.engine.source.recorded.RecordedSpec
import com.nordinary.hush.models.SoundGroup
import com.nordinary.hush.models.SoundInfo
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
) {

  private val root = File(context.filesDir, DIRECTORY)
  private val mutex = Mutex()
  private val installedFlow = MutableStateFlow<List<InstalledPack>?>(null)
  private var isRecovered = false

  /**
   * Emits the installed packs, ordered by name. Packs that fail to load are left out.
   */
  val installed: Flow<List<InstalledPack>> = installedFlow
    .onStart { ensureLoaded() }
    .filterNotNull()

  fun entries(): Flow<List<SoundCatalog.Entry>> = installed.map { packs -> packs.flatMap { it.entries() } }

  suspend fun get(id: String): InstalledPack? = installed.first().firstOrNull { it.pack.id == id }

  /**
   * Returns a new empty directory to extract a pack into before [commit].
   */
  suspend fun createStagingDir(): File {
    ensureLoaded()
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
   * Deletes the files of [pack].
   */
  suspend fun delete(pack: InstalledPack) = withContext(NonCancellable) {
    mutex.withLock {
      withContext(Dispatchers.IO) { pack.dir.deleteRecursively() }
      reload()
    }
  }

  /**
   * Deletes a directory from [createStagingDir].
   */
  suspend fun discard(staging: File) {
    withContext(NonCancellable + Dispatchers.IO) { staging.deleteRecursively() }
  }

  private suspend fun ensureLoaded() = mutex.withLock { if (installedFlow.value == null) reload() }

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

  fun entries(): List<SoundCatalog.Entry> = pack.sounds.map { sound ->
    val info = SoundInfo(
      id = SoundPack.soundId(pack.id, sound.key),
      group = sound.group,
      name = sound.nameText,
      description = sound.descriptionText,
      iconRes = ICONS[sound.icon] ?: GROUP_ICONS.getValue(sound.group),
      credits = sound.credits,
      pack = pack.nameText,
    )

    val spec = RecordedSpec(
      bed = sound.bed?.let { BedSpec(clipRef(it.clip), it.crossfadeFrames) },
      layers = sound.layers.map { layer -> LayerSpec(layer.clips.map(::clipRef), layer.params) },
    )

    SoundCatalog.Entry(info, SoundCatalog.Source.Recorded(spec))
  }

  private fun clipRef(clip: PackClip) = ClipRef(ClipSource.File(File(dir, clip.file).path), clip.frames)

  private companion object {
    val ICONS = mapOf(
      "airplane" to R.drawable.ic_sound_airplane,
      "alarm_clock" to R.drawable.ic_sound_alarm_clock,
      "cafe" to R.drawable.ic_sound_cafe,
      "campfire" to R.drawable.ic_sound_campfire,
      "cat" to R.drawable.ic_sound_cat,
      "city" to R.drawable.ic_sound_city,
      "clock" to R.drawable.ic_sound_clock,
      "crickets" to R.drawable.ic_sound_crickets,
      "fan" to R.drawable.ic_sound_fan,
      "forest" to R.drawable.ic_sound_forest,
      "frogs" to R.drawable.ic_sound_frogs,
      "heart" to R.drawable.ic_sound_heart,
      "home" to R.drawable.ic_sound_home,
      "ice" to R.drawable.ic_sound_ice,
      "laundry" to R.drawable.ic_sound_laundry,
      "noise" to R.drawable.ic_sound_noise,
      "ocean" to R.drawable.ic_sound_ocean,
      "pencil" to R.drawable.ic_sound_pencil,
      "rain" to R.drawable.ic_sound_rain,
      "rain_heavy" to R.drawable.ic_sound_rain_heavy,
      "rain_light" to R.drawable.ic_sound_rain_light,
      "rain_window" to R.drawable.ic_sound_rain_window,
      "rumble" to R.drawable.ic_sound_rumble,
      "shower" to R.drawable.ic_sound_shower,
      "stream" to R.drawable.ic_sound_stream,
      "surf" to R.drawable.ic_sound_surf,
      "thunder" to R.drawable.ic_sound_thunder,
      "traffic" to R.drawable.ic_sound_traffic,
      "train" to R.drawable.ic_sound_train,
      "trees" to R.drawable.ic_sound_trees,
      "waterfall" to R.drawable.ic_sound_waterfall,
      "wind" to R.drawable.ic_sound_wind,
    )

    val GROUP_ICONS = mapOf(
      SoundGroup.NOISE to R.drawable.ic_sound_noise,
      SoundGroup.WATER to R.drawable.ic_sound_rain,
      SoundGroup.NATURE to R.drawable.ic_sound_wind,
      SoundGroup.PLACES to R.drawable.ic_sound_city,
      SoundGroup.HOME to R.drawable.ic_sound_home,
    )
  }
}
