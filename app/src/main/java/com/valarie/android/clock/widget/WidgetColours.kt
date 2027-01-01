package com.valarie.android.clock.widget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import com.valarie.android.clock.data.ColourSource
import com.valarie.android.clock.data.WidgetConfig
import com.valarie.android.clock.ui.theme.ConceptDark
import com.valarie.android.clock.ui.theme.ConceptLight

/**
 * The widget's colours, resolved without Compose.
 *
 * `ColorScheme` is a plain data class, so the same schemes the app uses are reachable from a
 * `BroadcastReceiver`.
 */
object WidgetColours {

    fun resolve(context: Context, config: WidgetConfig): FaceRenderer.Colours {
        val dark = systemDark(context)
        val usesWallpaper = config.colour == ColourSource.FOLLOW_APP || config.colour == ColourSource.DYNAMIC
        val scheme: ColorScheme = when {
            usesWallpaper && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamic(context, dark)
            // The app's own fallback below API 31, so "match the app" stays identical.
            config.colour == ColourSource.FOLLOW_APP -> if (dark) ConceptDark else ConceptLight
            else -> if (dark) config.palette.dark else config.palette.light
        }

        // Seven roles, not one accent repeated.
        //
        // Every one of these is drawn on the *neutral* surface family, and that is deliberate:
        // M3 guarantees contrast within a container/on-container pair and for the accent roles
        // against `surface`, but it guarantees nothing for tertiary-on-primaryContainer. So the
        // face stays a surface role, one that in a dynamic scheme is already wallpaper-tinted, and
        // the three hands are free to be genuinely different colours on top of it.
        //
        // The hands run primary → tertiary → secondary in that order, and the order is the point.
        // In a *dynamic* scheme `secondary` is a desaturated near-copy of `primary`, and putting
        // those two on the hour and minute hands makes the pair read as one colour. By contrast
        // `tertiary` is rotated well off the seed. So the two hands the eye actually reads take
        // primary and tertiary, and secondary goes to the second hand, which is a hairline in
        // motion and does not have to fight for separation.
        //
        // The minor indices drop to `onSurfaceVariant` so a dial with four numerals and eight dots
        // reads as two levels rather than twelve equal marks.
        return FaceRenderer.Colours(
            face = scheme.surfaceContainerHigh.toArgb(),
            onFace = scheme.onSurface.toArgb(),
            minor = scheme.onSurfaceVariant.toArgb(),
            outline = scheme.outlineVariant.toArgb(),
            accent = scheme.primary.toArgb(),
            hourHand = scheme.primary.toArgb(),
            minuteHand = scheme.tertiary.toArgb(),
            secondHand = scheme.secondary.toArgb(),
            // Neutral, because the pin sits on top of all three hands and matching any one of them
            // would make that hand look severed at the centre.
            pin = scheme.onSurface.toArgb(),
        )
    }

    private fun dynamic(context: Context, dark: Boolean): ColorScheme =
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

    /** The system's night mode. */
    private fun systemDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
}
