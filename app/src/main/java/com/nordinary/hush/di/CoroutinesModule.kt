package com.nordinary.hush.di

import com.nordinary.hush.AppDispatchers
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CoroutinesModule {

  @Provides
  @Singleton
  fun appDispatchers(): AppDispatchers {
    return AppDispatchers(io = Dispatchers.IO)
  }
}
