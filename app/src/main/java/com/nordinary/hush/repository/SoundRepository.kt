package com.nordinary.hush.repository

import com.nordinary.hush.AppDispatchers
import com.nordinary.hush.data.AppDatabase
import com.nordinary.hush.models.Sound
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.models.SoundTag
import com.nordinary.hush.models.toDomainEntity
import com.nordinary.hush.repository.errors.SoundNotFoundError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implements a data access layer for fetching sound related data from the local sound library.
 */
@Singleton
class SoundRepository @Inject constructor(
  private val appDb: AppDatabase,
  private val appDispatchers: AppDispatchers,
) {

  /**
   * Returns a [Flow] that emits a list of available [SoundInfo]s as a [Resource].
   */
  fun listInfo(): Flow<Resource<List<SoundInfo>>> = flow {
    emit(Resource.Success(appDb.sounds().listInfo().toDomainEntity()))
  }.flowOn(appDispatchers.io)

  /**
   * Returns a [Flow] that emits the [Sound] with the given [soundId] as a [Resource]. It emits
   * [Resource.Failure] with [SoundNotFoundError] if the sound with [soundId] doesn't exist.
   */
  fun get(soundId: String): Flow<Resource<Sound>> = flow {
    val sound = appDb.sounds().get(soundId)?.toDomainEntity()
    emit(if (sound != null) Resource.Success(sound) else Resource.Failure(SoundNotFoundError))
  }.flowOn(appDispatchers.io)

  /**
   * Returns a [Flow] that emits a list of all [SoundTag]s as a [Resource].
   */
  fun listTags(): Flow<Resource<List<SoundTag>>> = flow {
    emit(Resource.Success(appDb.sounds().listTags().toDomainEntity()))
  }.flowOn(appDispatchers.io)
}
