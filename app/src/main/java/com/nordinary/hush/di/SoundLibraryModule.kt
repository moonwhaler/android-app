package com.nordinary.hush.di

import android.content.Context
import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.engine.source.recorded.ClipLoader
import com.nordinary.hush.engine.source.recorded.OpusClipLoader
import com.nordinary.hush.packs.PackRepository
import com.nordinary.hush.repository.UserSoundRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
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
  fun soundLibrary(userSoundRepository: UserSoundRepository, packRepository: PackRepository): SoundLibrary {
    return SoundLibrary(
      userSoundRepository.entries(),
      packRepository.entries(),
      CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )
  }

  @Provides
  fun clipLoader(@ApplicationContext context: Context): ClipLoader = OpusClipLoader(context.assets)
}
