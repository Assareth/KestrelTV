package com.nuvio.tv.core.performance

import coil3.memory.MemoryCache
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CoilImageMemoryCacheApplier
    @Inject
    constructor() : PerformanceImageCacheApplier {
        private val lock = Any()
        private var memoryCache: MemoryCache? = null
        private var appliedMaxBytes: Long = UNSET
        private var pendingBudget: ImageBudget? = null

        fun attach(memoryCache: MemoryCache) {
            synchronized(lock) {
                this.memoryCache = memoryCache
                appliedMaxBytes = UNSET
                pendingBudget?.let(::applyLocked)
            }
        }

        override fun apply(budget: ImageBudget) {
            synchronized(lock) {
                pendingBudget = budget
                applyLocked(budget)
            }
        }

        private fun applyLocked(budget: ImageBudget) {
            val targetBytes = budget.maxBytes.coerceIn(0L, budget.legacyCeilingBytes.coerceAtLeast(0L))
            val cache = memoryCache ?: return
            if (appliedMaxBytes == targetBytes) return
            // Coil's setMaxSize shrinks the strong LRU immediately; no clear/remove and no loader rebuild
            // so in-flight request cancellation, cached keys and image settings remain untouched.
            cache.maxSize = targetBytes
            appliedMaxBytes = targetBytes
        }

        private companion object {
            const val UNSET = -1L
        }
    }
