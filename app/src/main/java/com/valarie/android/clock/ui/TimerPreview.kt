package com.valarie.android.clock.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import com.valarie.android.clock.ui.screens.TimersScreen
import java.time.Duration

@Preview(showBackground = true, name = "Timer", widthDp = 360, heightDp = 640)
@Composable
fun TimerPreview() {
    MaterialTheme(colorScheme = lightColorScheme()) {
        TimersScreen(null, Duration.ZERO, 0L, {}, {}, {}, {}, {}, {}, {}, PaddingValues(16.dp))
    }
}
