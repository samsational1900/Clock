package com.valarie.android.clock.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.valarie.android.clock.data.WeekStart
import com.valarie.android.clock.ui.screens.AlarmsScreen

@Preview(showBackground = true, name = "Alarms", widthDp = 360, heightDp = 640)
@Composable
fun AlarmsPreview() {
    MaterialTheme(colorScheme = lightColorScheme()) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AlarmsScreen(emptyList(), WeekStart.MONDAY, {}, {}, PaddingValues(16.dp))
        }
    }
}
