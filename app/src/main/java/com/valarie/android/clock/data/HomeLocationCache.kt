package com.valarie.android.clock.data

import android.content.Context

/**
 * Last reverse-geocoded home place. The timezone is not a city: many different cities share
 * Africa/Lagos, for example. Keep the last real place so the home clock stays meaningful offline.
 */
internal data class HomeLocationPlace(
    val city: String,
    val region: String,
)

internal object HomeLocationCache {
    private const val PREFERENCES = "home_location"
    private const val KEY_CITY = "city"
    private const val KEY_REGION = "region"

    fun read(context: Context): HomeLocationPlace? {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val city = preferences.getString(KEY_CITY, null)?.trim()?.takeIf(String::isNotEmpty)
            ?: return null
        val region = preferences.getString(KEY_REGION, null).orEmpty()
        return HomeLocationPlace(city, region)
    }

    fun write(context: Context, place: HomeLocationPlace) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CITY, place.city)
            .putString(KEY_REGION, place.region)
            .apply()
    }
}
