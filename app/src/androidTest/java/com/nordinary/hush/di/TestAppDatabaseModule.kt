package com.nordinary.hush.di

import android.content.Context
import androidx.room.Room
import com.nordinary.hush.data.AppDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

/**
 * Gives every instrumented test a fresh in-memory database.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [AppDatabaseModule::class])
object TestAppDatabaseModule {

  @Provides
  @Singleton
  fun appDatabase(@ApplicationContext context: Context): AppDatabase {
    return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
  }
}
