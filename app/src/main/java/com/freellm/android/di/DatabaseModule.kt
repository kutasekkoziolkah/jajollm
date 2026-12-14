package com.freellm.android.di

import android.content.Context
import com.freellm.android.data.db.AppDatabase
import com.freellm.android.data.repository.ProviderRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ApplicationComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton

@Module
@InstallIn(ApplicationComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.getInstance(context)
    }

    @Provides
    @Singleton
    fun provideProviderRepository(database: AppDatabase): ProviderRepository {
        return ProviderRepository(
            providerDao = database.providerDao(),
            apiKeyDao = database.apiKeyDao(),
            requestLogDao = database.requestLogDao(),
            appSettingsDao = database.appSettingsDao()
        )
    }
}