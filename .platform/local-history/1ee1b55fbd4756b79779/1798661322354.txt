package com.valarie.android.clock.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import com.valarie.android.clock.core.Stopwatch
import com.valarie.android.clock.ui.screens.StopwatchScreen

@Preview(showBackground = true, name = "Stopwatch", widthDp = 360, heightDp = 640)
@Composable
fun StopwatchPreview() {
    MaterialTheme(colorScheme = lightColorScheme()) {
        StopwatchScreen(Stopwatch(), Long.MAX_VALUE, {}, {}, {}, PaddingValues(16.dp))
    }
}
