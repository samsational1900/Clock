package com.valarie.android.clock

import android.app.Application
import com.valarie.android.clock.data.AlarmCategoryPipeline

/**
 * Application-wide initialization point.
 */
class AppCore : Application() {
    override fun onCreate() {
        super.onCreate()
        AlarmCategoryPipeline.ensureInitialized(this)
    }
}
