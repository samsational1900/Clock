package com.valarie.android.clock.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import com.valarie.android.clock.data.WorldClockSettings
import com.valarie.android.clock.ui.screens.WorldClockScreen
import java.time.ZoneId

@Preview(showBackground = true, name = "World clock", widthDp = 360, heightDp = 640)
@Composable
fun WorldClockPreview() {
    MaterialTheme(colorScheme = lightColorScheme()) {
        WorldClockScreen(emptyList(), ZoneId.of("UTC"), 0L, WorldClockSettings(), {}, PaddingValues(16.dp))
    }
}
