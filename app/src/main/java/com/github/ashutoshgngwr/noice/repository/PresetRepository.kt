package com.github.ashutoshgngwr.noice.repository

import android.net.Uri
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.room.withTransaction
import com.github.ashutoshgngwr.noice.AppDispatchers
import com.github.ashutoshgngwr.noice.data.AppDatabase
import com.github.ashutoshgngwr.noice.data.models.DefaultPresetsSyncVersionDto
import com.github.ashutoshgngwr.noice.di.AppCoroutineScope
import com.github.ashutoshgngwr.noice.models.Preset
import com.github.ashutoshgngwr.noice.models.PresetsExport
import com.github.ashutoshgngwr.noice.models.toDomainEntity
import com.github.ashutoshgngwr.noice.models.toRoomDto
import com.google.gson.Gson
import com.google.gson.JsonIOException
import com.google.gson.JsonParseException
import com.google.gson.JsonSyntaxException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.DateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PresetRepository @Inject constructor(
  private val appDb: AppDatabase,
  private val gson: Gson,
  @AppCoroutineScope appScope: CoroutineScope,
  private val appDispatchers: AppDispatchers,
) {

  init {
    appScope.launch(appDispatchers.io) { syncDefaultPresets() }
  }

  /**
   * Saves the given preset. It overwrites the existing preset with the same id if it exists.
   *
   * @throws IllegalArgumentException if [Preset.id] is missing.
   */
  suspend fun save(preset: Preset) {
    require(preset.id.isNotBlank()) { "preset must contain a valid ID" }
    appDb.presets().save(preset.toRoomDto(gson))
  }

  /**
   * Deletes the preset with given id. No-op if such a preset doesn't exist.
   */
  suspend fun delete(id: String) {
    appDb.presets().deleteById(id)
  }

  /**
   * @returns a paging data flow to page all saved presets.
   */
  fun pagingDataFlow(nameFilter: String = ""): Flow<PagingData<Preset>> {
    return Pager(PagingConfig(pageSize = 20)) { appDb.presets().pagingSource("%${nameFilter}%") }
      .flow
      .map { pagingData -> pagingData.map { it.toDomainEntity(gson) } }
  }

  /**
   * @return the preset with given id. Returns `null` if the [Preset] with given id doesn't exist.
   */
  suspend fun get(id: String): Preset? {
    return appDb.presets()
      .getById(id)
      ?.toDomainEntity(gson)
  }

  /**
   * @return a [Flow] that emits the first preset that only contains the given [soundStates].
   */
  fun getBySoundStatesFlow(soundStates: SortedMap<String, Float>): Flow<Preset?> {
    return appDb.presets()
      .getBySoundStatesJsonFlow(gson.toJson(soundStates))
      .map { it?.toDomainEntity(gson) }
  }

  /**
   * @return a [Preset] randomly picked from the saved presets or `null` if there are no saved
   * presets.
   */
  suspend fun getRandom(): Preset? {
    return appDb.presets()
      .getRandom()
      ?.toDomainEntity(gson)
  }

  /**
   * @return the preset that falls next to the [currentPreset] when all saved presets are ordered by
   * their name. If the [currentPreset] is the last one in succession, it returns the first preset.
   */
  suspend fun getNextPreset(currentPreset: Preset): Preset? {
    return (appDb.presets()
      .getNextOrderedByName(currentPreset.name)
      ?: appDb.presets().getFirstOrderedByName())
      ?.toDomainEntity(gson)
  }

  /**
   * @return the preset that falls just before the [currentPreset] when all saved presets are
   * ordered by their name. If the [currentPreset] is the first one in succession, it returns the
   * last preset.
   */
  suspend fun getPreviousPreset(currentPreset: Preset): Preset? {
    return (appDb.presets()
      .getPreviousOrderedByName(currentPreset.name)
      ?: appDb.presets().getLastOrderedByName())
      ?.toDomainEntity(gson)
  }

  /**
   * @return `true` if a preset with the given [name] already exists.
   */
  suspend fun existsByName(name: String): Boolean {
    return appDb.presets().countByName(name) > 0
  }

  /**
   * Writes all saved presets present in the storage to the given [OutputStream]. The output format
   * is JSON.
   */
  @Throws(JsonIOException::class)
  suspend fun exportTo(stream: OutputStream): Unit = withContext(appDispatchers.io) {
    val export = appDb.presets()
      .list()
      .map { it.toDomainEntity(gson) }
      .let { presets ->
        PresetsExport(
          presets = presets,
          exportedAt = DateFormat.getDateTimeInstance().format(Date()),
        )
      }

    val gson = gson.newBuilder().setPrettyPrinting().create()
    OutputStreamWriter(stream).use { gson.toJson(export, it) }
  }

  /**
   * Reads and saves the presets from an [InputStream] that has the data that was exported using
   * [exportTo]. It overwrites any existing presets in the storage.
   */
  @Throws(JsonIOException::class, JsonSyntaxException::class, IllegalArgumentException::class)
  suspend fun importFrom(stream: InputStream): Unit = withContext(appDispatchers.io) {
    val export = InputStreamReader(stream).use { gson.fromJson(it, PresetsExport::class.java) }
    if (export?.version != PresetsExport.VERSION_STRING) {
      throw JsonParseException("unknown preset export version: ${export?.version}")
    }

    appDb.withTransaction {
      appDb.presets().deleteAll()
      export.presets.forEach { save(it) }
    }
  }

  /**
   * Decodes a preset from a self-contained URL generated using [writeAsUrl].
   *
   * @return the contained [Preset] if the URL is valid, or `null` [Preset] if the URL is invalid.
   */
  fun readFromUrl(url: String): Preset? {
    val uri = Uri.parse(url)
    if (uri.getQueryParameter(URI_PARAM_VERSION) != URI_VERSION_1) {
      return null
    }

    val name = uri.getQueryParameter(URI_PARAM_NAME) ?: ""
    val soundStatesJson = uri.getQueryParameter(URI_PARAM_SOUND_STATES) ?: return null
    return try {
      Preset(name, gson.fromJson(soundStatesJson, Preset.GSON_TYPE_SOUND_STATES))
    } catch (e: JsonSyntaxException) {
      null
    }
  }

  /**
   * Encodes the preset to a self-contained URL.
   */
  fun writeAsUrl(preset: Preset): String {
    return Uri.Builder()
      .scheme(URI_SCHEME)
      .authority(URI_AUTHORITY_PRESET)
      .appendQueryParameter(URI_PARAM_VERSION, URI_VERSION_1)
      .appendQueryParameter(URI_PARAM_NAME, preset.name)
      .appendQueryParameter(URI_PARAM_SOUND_STATES, gson.toJson(preset.soundStates))
      .build()
      .toString()
  }

  private suspend fun syncDefaultPresets() = appDb.withTransaction {
    val syncFrom = 1 + (appDb.presets().getDefaultPresetsSyncedVersion() ?: -1)

    DEFAULT_PRESETS.subList(syncFrom, DEFAULT_PRESETS.size)
      .flatMap { gson.fromJson(it, Array<Preset>::class.java).toList() }
      .forEach { save(it) }

    appDb.presets()
      .saveDefaultPresetsSyncVersion(DefaultPresetsSyncVersionDto(DEFAULT_PRESETS.size - 1))
  }

  companion object {
    private const val URI_PARAM_VERSION = "v"
    private const val URI_PARAM_NAME = "n"
    private const val URI_PARAM_SOUND_STATES = "s"

    private const val URI_VERSION_1 = "1"

    const val URI_SCHEME = "noice"
    const val URI_AUTHORITY_PRESET = "preset"

    /**
     * A versioned map of default presets such that presets added in later versions can be added to
     * an existing user's saved presets without recreating the ones that user had already deleted.
     */
    private val DEFAULT_PRESETS = emptyList<String>()
  }
}
