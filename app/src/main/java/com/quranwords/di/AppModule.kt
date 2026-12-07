package com.quranwords.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import com.quranwords.core.di.IoDispatcher
import com.quranwords.core.util.BuildInfo
import com.quranwords.data.local.QuranDbConnection
import com.quranwords.data.remote.DatabaseDownloadManager
import com.quranwords.data.remote.ManifestRemoteDataSource
import com.quranwords.data.repository.DbUpdateRepositoryImpl
import com.quranwords.data.repository.QuranRepositoryImpl
import com.quranwords.domain.repository.DatabaseDownloadRepository
import com.quranwords.domain.repository.DbUpdateRepository
import com.quranwords.domain.repository.QuranRepository
import com.quranwords.domain.repository.UserPreferencesRepository
import com.quranwords.domain.usecase.CheckDbUpdateUseCase
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.MINUTES)
            .build()
    }

    @Provides
    @Singleton
    fun provideDatabaseDownloadManager(
        @ApplicationContext context: Context,
        client: OkHttpClient,
        dbConnection: QuranDbConnection,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): DatabaseDownloadManager {
        return DatabaseDownloadManager(context, client, dbConnection, ioDispatcher)
    }

    @Provides
    @Singleton
    fun provideDatabaseDownloadRepository(
        manager: DatabaseDownloadManager
    ): DatabaseDownloadRepository = manager

    @Provides
    @Singleton
    fun provideManifestRemoteDataSource(
        client: OkHttpClient,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): ManifestRemoteDataSource {
        return ManifestRemoteDataSource(client, ioDispatcher)
    }

    @Provides
    @Singleton
    fun provideDbUpdateRepository(
        manifestSource: ManifestRemoteDataSource,
        preferences: UserPreferencesRepository,
        dbConnection: QuranDbConnection,
        buildInfo: BuildInfo
    ): DbUpdateRepository {
        return DbUpdateRepositoryImpl(manifestSource, preferences, dbConnection, buildInfo)
    }

    @Provides
    @Singleton
    fun provideCheckDbUpdateUseCase(
        repository: DbUpdateRepository
    ): CheckDbUpdateUseCase {
        return CheckDbUpdateUseCase(repository)
    }

    @Provides
    @Singleton
    fun provideQuranRepository(
        dbConnection: QuranDbConnection,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): QuranRepository {
        return QuranRepositoryImpl(dbConnection, ioDispatcher)
    }
}