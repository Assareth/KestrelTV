package com.nuvio.tv.data.local

import android.content.Context
import com.nuvio.tv.core.performance.PerformanceProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PerformanceProfilePreferences
    @Inject
    constructor(
        @param:ApplicationContext context: Context,
    ) {
        private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

        fun read(): PerformanceProfile = parse(preferences.getString(KEY_PROFILE, null))

        fun write(profile: PerformanceProfile): Boolean =
            preferences
                .edit()
                .putString(KEY_PROFILE, profile.name)
                .commit()

        companion object {
            const val PREFERENCES_NAME = "performance_profile"
            const val KEY_PROFILE = "selected_profile"

            fun parse(raw: String?): PerformanceProfile =
                PerformanceProfile.entries.firstOrNull { it.name == raw } ?: PerformanceProfile.AUTO

            fun read(context: Context): PerformanceProfile =
                parse(context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).getString(KEY_PROFILE, null))
        }
    }
