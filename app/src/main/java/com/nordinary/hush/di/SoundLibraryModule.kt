package com.nordinary.hush.di

import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.repository.UserSoundRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SoundLibraryModule {

  @Provides
  @Singleton
  fun soundLibrary(userSoundRepository: UserSoundRepository): SoundLibrary {
    return SoundLibrary(userSoundRepository.entries(), CoroutineScope(SupervisorJob() + Dispatchers.Default))
  }
}
