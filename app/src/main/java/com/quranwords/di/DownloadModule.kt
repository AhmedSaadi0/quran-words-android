package com.quranwords.di

import com.quranwords.data.remote.AndroidDatabaseDownloadServiceLauncher
import com.quranwords.data.remote.DatabaseDownloadServiceLauncher
import com.quranwords.data.local.QuranDbConnection
import com.quranwords.data.remote.DatabaseInstallSessionImpl
import com.quranwords.domain.repository.DatabaseInstallRepository
import com.quranwords.domain.repository.DatabaseStorage
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DownloadModule {

    @Binds
    @Singleton
    abstract fun bindDatabaseInstallRepository(
        impl: DatabaseInstallSessionImpl
    ): DatabaseInstallRepository

    @Binds
    @Singleton
    abstract fun bindDatabaseDownloadServiceLauncher(
        impl: AndroidDatabaseDownloadServiceLauncher
    ): DatabaseDownloadServiceLauncher

    @Binds
    @Singleton
    abstract fun bindDatabaseStorage(impl: QuranDbConnection): DatabaseStorage
}
