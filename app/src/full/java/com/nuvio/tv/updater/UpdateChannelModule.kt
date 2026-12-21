package com.nuvio.tv.updater

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object UpdateChannelModule {
    @Provides
    @Singleton
    fun provideUpdateChannelAuthorization(): UpdateChannelAuthorization = UpdateChannelAuthorization.fromBuildConfig()

    @Provides
    @Singleton
    @Named("updater")
    fun provideUpdaterOkHttpClient(): OkHttpClient = UpdaterNetworkPolicy.buildIsolatedClient()
}
