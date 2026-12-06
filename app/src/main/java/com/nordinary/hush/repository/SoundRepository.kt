package com.nordinary.hush.repository

import com.nordinary.hush.engine.SoundCatalog
import com.nordinary.hush.models.SoundInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides the sounds available in the library.
 */
@Singleton
class SoundRepository @Inject constructor() {

  /**
   * Returns a [Flow] that emits the list of available sounds.
   */
  fun listInfo(): Flow<List<SoundInfo>> = flowOf(SoundCatalog.entries.map { it.info })
}
