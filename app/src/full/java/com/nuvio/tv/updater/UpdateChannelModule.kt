package com.nuvio.tv.updater

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object UpdateChannelModule {
    @Provides
    @Singleton
    fun provideUpdateChannelAuthorization(): UpdateChannelAuthorization = UpdateChannelAuthorization.fromBuildConfig()
}
