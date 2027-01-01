package com.valarie.android.clock.data

import android.content.Context
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone

/**
 * Last reverse-geocoded home place. Keep the last real place so the home clock stays meaningful
 * offline; when it has never been resolved, use the device timezone as a useful local fallback.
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

    /** Turn Africa/Lagos into Lagos when GPS or network location is unavailable. */
    fun fromTimeZone(zone: ZoneId): HomeLocationPlace {
        val parts = zone.id.split('/')
        val city = parts.lastOrNull()
            ?.replace('_', ' ')
            ?.takeIf(String::isNotBlank)
            ?: zone.id
        val region = TimeZone.getTimeZone(zone.id)
            .getDisplayName(false, TimeZone.LONG, Locale.getDefault())
            .takeIf(String::isNotBlank)
            ?: parts.dropLast(1).joinToString(" · ").replace('_', ' ')
                .ifBlank { "Local time zone" }
        return HomeLocationPlace(city = city, region = region)
    }
}
