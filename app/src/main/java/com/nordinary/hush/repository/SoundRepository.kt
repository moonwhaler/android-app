package com.nordinary.hush.repository

import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.models.SoundInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides the sounds available in the library.
 */
@Singleton
class SoundRepository @Inject constructor(private val soundLibrary: SoundLibrary) {

  /**
   * Returns a [Flow] that emits the list of available sounds.
   */
  fun listInfo(): Flow<List<SoundInfo>> = soundLibrary.entries.filterNotNull().map { entries ->
    entries.map { it.info }
  }
}
