package com.nuvio.tv.core.di

import android.os.SystemClock
import com.nuvio.tv.core.performance.AndroidPerformanceSignalSource
import com.nuvio.tv.core.performance.CoilImageMemoryCacheApplier
import com.nuvio.tv.core.performance.HandlerPerformanceDeadlineScheduler
import com.nuvio.tv.core.performance.PerformanceClock
import com.nuvio.tv.core.performance.PerformanceDeadlineScheduler
import com.nuvio.tv.core.performance.PerformanceImageCacheApplier
import com.nuvio.tv.core.performance.PerformanceSignalSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class PerformanceProfileIoDispatcher

@Module
@InstallIn(SingletonComponent::class)
abstract class PerformanceModule {
    @Binds
    @Singleton
    abstract fun bindPerformanceSignalSource(impl: AndroidPerformanceSignalSource): PerformanceSignalSource

    @Binds
    @Singleton
    abstract fun bindPerformanceImageCacheApplier(impl: CoilImageMemoryCacheApplier): PerformanceImageCacheApplier

    companion object {
        @Provides
        @Singleton
        fun providePerformanceClock(): PerformanceClock = PerformanceClock { SystemClock.elapsedRealtime() }

        @Provides
        @Singleton
        fun providePerformanceDeadlineScheduler(): PerformanceDeadlineScheduler = HandlerPerformanceDeadlineScheduler()

        @Provides
        @Singleton
        @PerformanceProfileIoDispatcher
        fun providePerformanceProfileIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
    }
}
