package com.valarie.android.clock.ui

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Reads the device's 12/24-hour preference and observes changes while the clock UI is composed.
 */
@Composable
fun rememberDeviceUses24HourFormat(): Boolean {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var uses24Hour by remember(context, configuration) {
        mutableStateOf(DateFormat.is24HourFormat(context))
    }

    DisposableEffect(context, configuration, lifecycleOwner) {
        fun refresh() {
            uses24Hour = DateFormat.is24HourFormat(context)
        }

        val settingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        val setting = Settings.System.getUriFor(Settings.System.TIME_12_24)
        context.contentResolver.registerContentObserver(setting, false, settingsObserver)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        refresh()

        onDispose {
            context.contentResolver.unregisterContentObserver(settingsObserver)
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    return uses24Hour
}
