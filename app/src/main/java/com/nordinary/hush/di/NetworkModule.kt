package com.nordinary.hush.di

import com.nordinary.hush.BuildConfig
import com.nordinary.hush.net.HttpClient
import com.nordinary.hush.net.OnlineEndpoints
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

  @Provides
  @Singleton
  fun httpClient(): HttpClient = HttpClient("Hush/${BuildConfig.VERSION_NAME}", allowLoopbackHttp = BuildConfig.DEBUG)

  @Provides
  @Singleton
  fun onlineEndpoints(): OnlineEndpoints = OnlineEndpoints(
    packIndexUrl = BuildConfig.PACK_INDEX_URL,
    gitHubApiUrl = "https://api.github.com",
    freesoundApiUrl = "https://freesound.org/apiv2",
  )
}
