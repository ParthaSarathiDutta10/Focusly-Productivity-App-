package com.focusly.app.core.database

import android.content.Context
import androidx.room.Room
import com.focusly.app.data.repository.LocalRepository
import com.focusly.app.domain.repository.AppRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
  @Provides
  @Singleton
  fun database(@ApplicationContext context: Context): FocuslyDatabase =
    Room.databaseBuilder(context, FocuslyDatabase::class.java, "focusly.db")
      .addMigrations(DatabaseMigrations.MIGRATION_1_2, DatabaseMigrations.MIGRATION_2_3)
      .build()

  @Provides @Singleton fun repository(local: LocalRepository): AppRepository = local
}
